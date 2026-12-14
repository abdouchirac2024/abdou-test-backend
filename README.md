# API de gestion de commandes

Test technique · API REST permettant de consulter un catalogue de produits, de passer
des commandes et d'en gérer le stock, avec authentification JWT et deux rôles.

**Spring Boot 3.5 · Java 21 · PostgreSQL 16 · Flyway · Testcontainers**

Frontend associé : [abdou-test-frontend](https://github.com/abdouchirac2024/abdou-test-frontend)

---

## Liens

| | |
|---|---|
| **API en ligne** | https://abdou-test-api.onrender.com |
| **Swagger** | https://abdou-test-api.onrender.com/swagger-ui.html |
| **Frontend** | https://abdou-test-frontend.vercel.app |

### Comptes de démonstration

| Rôle | Email | Mot de passe |
|---|---|---|
| USER | `client@example.com` | `TourEiffel42` |
| ADMIN | `admin@example.com` | _transmis avec les liens_ |

> Les identifiants administrateur ne figurent pas dans ce dépôt public : ils donnent
> le droit de créer et supprimer des produits. Ils sont transmis séparément, avec les
> liens. N'importe qui peut en revanche créer son propre compte `USER` depuis la page
> d'inscription.

**Pour essayer l'API directement :** ouvrez Swagger, appelez `POST /api/auth/login`,
copiez le champ `token`, puis cliquez sur **Authorize** en haut à droite et collez-le.

> **Démarrage à froid.** L'API est hébergée sur le plan gratuit de Render : le service
> s'arrête après 15 minutes sans trafic. Le tout premier appel peut donc prendre
> jusqu'à une minute, le temps que le conteneur redémarre. Les suivants sont immédiats.
>
> **La base gratuite expire le 12 janvier 2027.** Au-delà, il faudrait la recréer ou
> basculer `DB_URL` vers un autre hébergeur — le code n'aurait rien à changer.
>
> **Une connexion prend environ une seconde, et c'est voulu.** Le temps est consommé
> par BCrypt, délibérément lent pour rendre une attaque par force brute coûteuse.
> Sur les 0,1 CPU du plan gratuit, cela se voit ; l'accélérer reviendrait à affaiblir
> le hachage.

---

## Lancer le projet

### Avec Docker (recommandé)

Une seule commande lance PostgreSQL et l'API :

```bash
cp .env.example .env     # puis renseigner les valeurs, voir ci-dessous
docker compose up --build
```

L'API écoute sur `http://localhost:8080`, Swagger sur
`http://localhost:8080/swagger-ui.html`.

Générer un secret JWT valide (au moins 256 bits) :

```bash
openssl rand -base64 48
```

### Sans Docker

Il faut un PostgreSQL joignable, puis :

```bash
export DB_URL=jdbc:postgresql://localhost:5432/orders
export DB_USER=orders
export DB_PASSWORD=...
export JWT_SECRET=$(openssl rand -base64 48)
export ADMIN_EMAIL=admin@example.com
export ADMIN_PASSWORD=...
./mvnw spring-boot:run      # ou : mvn spring-boot:run
```

### Variables d'environnement

Toutes sont documentées dans [`.env.example`](.env.example). Aucune valeur par défaut
n'est codée en dur pour les secrets : l'application refuse de démarrer si `JWT_SECRET`
fait moins de 32 caractères.

| Variable | Rôle |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Connexion PostgreSQL (format JDBC) |
| `JWT_SECRET` | Clé de signature HMAC-SHA256, ≥ 256 bits |
| `JWT_EXPIRATION_MS` | Durée de validité du jeton (défaut : 1 h) |
| `CORS_ALLOWED_ORIGINS` | URL(s) du frontend autorisées |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Compte ADMIN créé au premier démarrage |

---

## Tester

```bash
mvn test
```

23 tests : 15 unitaires sur la logique de commande (Mockito, sans base) et 8 tests
d'intégration de bout en bout sur un vrai PostgreSQL lancé par Testcontainers.
**Docker doit tourner** pour les tests d'intégration.

Une [collection Postman](postman/collection.json) couvre les 24 requêtes de l'API,
cas d'erreur compris. Les jetons et identifiants s'enregistrent automatiquement :
lancer le dossier 1, puis 2, puis 3.

---

## Endpoints

| Méthode | Route | Accès |
|---|---|---|
| `POST` | `/api/auth/register` | public |
| `POST` | `/api/auth/login` | public |
| `GET` | `/api/products` | public — paginé, `search`, `minPrice`, `maxPrice` |
| `GET` | `/api/products/{id}` | public |
| `POST` | `/api/products` | ADMIN |
| `PUT` | `/api/products/{id}` | ADMIN |
| `DELETE` | `/api/products/{id}` | ADMIN |
| `POST` | `/api/orders` | USER connecté |
| `GET` | `/api/orders` | ses commandes ; toutes pour l'ADMIN |
| `GET` | `/api/orders/{id}` | propriétaire ou ADMIN |
| `PATCH` | `/api/orders/{id}/pay` | **ADMIN** — constate l'encaissement |
| `PATCH` | `/api/orders/{id}/cancel` | propriétaire ou ADMIN |

---

## Choix techniques

### Organisation par fonctionnalité

Le code est rangé par domaine (`auth/`, `user/`, `product/`, `order/`, `common/`)
plutôt qu'en couches (`controllers/`, `services/`, `repositories/`). Tout ce qui
concerne les commandes est dans un seul dossier : on ouvre `order/` et on a la
fonctionnalité entière sous les yeux, au lieu de naviguer entre trois dossiers.

### Stock et concurrence

C'est le point sensible du sujet. `OrderService.create()` porte `@Transactional` et
charge chaque produit avec un **verrou pessimiste** (`SELECT ... FOR UPDATE`, via
`@Lock(PESSIMISTIC_WRITE)`).

Sans ce verrou, deux commandes simultanées sur le dernier article liraient toutes
les deux un stock de 1, l'accepteraient toutes les deux, et le stock finirait à −1.
Avec le verrou, la seconde transaction attend la fin de la première et relit un stock
à jour. Un test d'intégration lance réellement deux commandes concurrentes pour le
vérifier — et échoue bien si l'on retire le verrou.

Deux précautions complémentaires :

- **Les identifiants sont triés avant le verrouillage.** Deux commandes portant sur
  les mêmes produits dans un ordre différent les verrouilleraient en ordre inverse et
  s'attendraient mutuellement (interblocage).
- **Les quantités d'un même produit sont regroupées.** Deux lignes de 2 unités sur un
  stock de 3 passeraient chacune leur propre contrôle ; regroupées en une ligne de 4,
  elles sont correctement refusées.

Si un seul produit manque, l'exception remonte et la transaction est annulée en
entier : une commande est acceptée complètement ou pas du tout.

### Cycle de vie d'une commande

```
            ┌──────────────┐
            │  EN_ATTENTE  │   stock déjà décrémenté
            └──────┬───────┘
          ADMIN    │    propriétaire ou ADMIN
         ┌─────────┴─────────┐
         ▼                   ▼
    ┌─────────┐        ┌──────────┐
    │  PAYEE  │        │ ANNULEE  │  stock remis en vente
    └─────────┘        └──────────┘
       final               final
```

Le paiement est **réservé à l'ADMIN** : c'est lui qui constate l'encaissement, un
client ne peut pas se déclarer payeur. Il ne touche pas au stock, déjà décrémenté à
la création. Une commande `ANNULEE` n'est pas payable — elle a rendu son stock, la
payer vendrait une marchandise remise en rayon.

### Annulation

Possible uniquement depuis `EN_ATTENTE`. Une commande `PAYEE` a donné lieu à un
encaissement : remettre le stock sans rembourser serait incohérent, cela relève d'un
remboursement et non d'une annulation. Une commande déjà `ANNULEE` recréditerait le
stock une seconde fois. Le changement de statut et la remise en stock sont dans la
même transaction.

### Visibilité : 404 plutôt que 403

Un USER qui demande la commande d'un autre reçoit **404**, pas 403. Un 403
confirmerait que la commande existe et permettrait d'énumérer les identifiants pour
deviner le volume d'activité du site. Pour cet utilisateur, la commande n'existe
simplement pas.

Le filtrage est fait dans le service, pas par un paramètre de requête : un
`?userId=autre` suffirait sinon à lire les commandes d'autrui.

### Format d'erreur unique

Toutes les erreurs ont la même forme, produite par un `@RestControllerAdvice` :

```json
{
  "timestamp": "2026-12-11T09:30:00Z",
  "status": 409,
  "error": "INSUFFICIENT_STOCK",
  "message": "Stock insuffisant pour 'Clavier' : demandé 5, disponible 2",
  "path": "/api/orders",
  "details": []
}
```

`error` est un code stable sur lequel le frontend peut se brancher ; `message` est
destiné à l'humain et peut changer. Les erreurs de validation listent les champs
fautifs dans `details`.

Les erreurs levées **avant** le contrôleur (jeton absent ou expiré, rôle insuffisant)
ne passent pas par le `@RestControllerAdvice` : elles surviennent dans la chaîne de
filtres de Spring Security. Un `AuthenticationEntryPoint` et un `AccessDeniedHandler`
dédiés y réécrivent le même format, pour que l'API n'ait vraiment qu'une seule forme
d'erreur.

### Sécurité

- Mots de passe hachés avec **BCrypt**, jamais sérialisés : les contrôleurs renvoient
  des DTO, pas les entités.
- **Limitation des tentatives d'authentification** : au-delà de 10 essais par quart
  d'heure et par origine, l'API répond `429` avec un en-tête `Retry-After`. Le compte
  se fait par **origine et non par compte** : verrouiller un compte après N échecs
  transformerait l'attaque en déni de service, il suffirait de saisir de mauvais mots
  de passe sur l'adresse d'un client pour l'empêcher de se connecter. Une
  authentification réussie remet le compteur à zéro.
- **Mots de passe faibles refusés** : huit caractères ne suffisent pas, « motdepasse »
  en fait dix. Sont rejetés les mots de passe les plus courants et ceux contenant la
  partie gauche de l'email. Pas d'exigence de majuscules et de symboles, qui pousse
  surtout à écrire « Password1! » sans gagner en résistance.
- L'inscription force le rôle `USER`. Le rôle `ADMIN` ne s'obtient que par les
  variables d'environnement au démarrage — pas de route d'élévation de rôle, pas
  d'administrateur en dur dans une migration.
- API **stateless**, aucune session serveur. CSRF désactivé en conséquence : la
  protection CSRF vise les sessions à cookie, or l'authentification se fait par un
  en-tête `Authorization` que le navigateur n'ajoute jamais de lui-même.
- Message de connexion volontairement vague (« Email ou mot de passe incorrect ») pour
  ne pas révéler quels emails sont inscrits.
- CORS sur une liste explicite d'origines, jamais `*`.
- Aucun secret dans le code : `application.yml` ne contient que des `${VARIABLE}`.

### Base de données

Le schéma est la propriété de **Flyway** ; Hibernate est en `ddl-auto: validate` et se
contente de vérifier la correspondance. Les prix sont en `NUMERIC(12,2)` et non en
flottant, qui ferait dériver les totaux. `order_items` fige le prix unitaire au moment
de la commande : si l'ADMIN change le prix ensuite, l'historique reste exact.
Les contraintes `CHECK` en base servent de dernier garde-fou si la vérification
applicative était contournée.

### Pagination

L'API renvoie un `PageResponse` maison plutôt que le `Page` de Spring Data, dont le
format JSON n'est pas garanti stable entre versions et qui expose des détails
internes. La taille de page est plafonnée à 100 : un `?size=100000` ne doit pas
pouvoir faire tomber l'API.

---

## Ce qui n'est pas fait

- **Pas de rafraîchissement de jeton.** Le JWT dure une heure, après quoi il faut se
  reconnecter. Un *refresh token* serait la suite logique, mais il demande un stockage
  côté serveur et une stratégie de révocation qui dépassent le cadre du test.
- **Aucun prestataire de paiement.** `PATCH /api/orders/{id}/pay` fait passer une
  commande à `PAYEE`, mais c'est l'ADMIN qui **constate** l'encaissement — il n'y a
  pas de transaction bancaire réelle. Brancher un prestataire supposerait des webhooks
  et une réconciliation.
- **Pas de mise à jour partielle des produits.** `PUT` remplace le produit entier ;
  un `PATCH` serait plus pratique côté frontend.
- **Pas de rôle intermédiaire.** Deux rôles seulement, comme demandé.
- **Couverture de tests concentrée sur les commandes**, conformément au sujet. Les
  produits et l'authentification sont couverts par les tests d'intégration, mais pas
  par des tests unitaires dédiés.
- **La limitation de tentatives vit en mémoire.** Avec plusieurs instances de l'API,
  chacune aurait son compteur et la limite réelle serait multipliée d'autant. Il
  faudrait alors un stockage partagé (Redis) ou une limitation au niveau de la
  passerelle. Pour un service unique, c'est suffisant et sans dépendance ajoutée.
- **Pas de vérification d'adresse email** à l'inscription : on peut créer un compte
  avec l'adresse de quelqu'un d'autre. Cela suppose un service d'envoi de courriels.
- **Un jeton ne peut pas être révoqué.** Un JWT sans état reste valide jusqu'à son
  expiration : la déconnexion ne fait qu'effacer le jeton côté navigateur. Un jeton
  volé resterait utilisable une heure. Une liste de révocation ou des jetons de
  rafraîchissement demanderaient un stockage côté serveur.
- **La liste des mots de passe courants est courte et figée.** En production, elle
  serait remplacée par un corpus de mots de passe compromis interrogé par préfixe de
  hash, pour ne jamais transmettre le mot de passe lui-même.

---

## Historique Git

Les commits suivent la convention [Conventional Commits](https://www.conventionalcommits.org/),
avec le type en anglais et la description en français :

```
feat(commande): créer une commande avec vérification et décrément du stock
```
