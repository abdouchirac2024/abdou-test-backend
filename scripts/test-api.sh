#!/usr/bin/env bash
#
# Scénario de bout en bout contre une API qui tourne vraiment, équivalent
# de la collection Postman mais rejouable en une commande.
#
#   docker compose up -d && ./scripts/test-api.sh
#
# À lancer sur une base vierge (docker compose down -v) : certaines
# vérifications comptent les résultats de recherche et supposent un
# catalogue vide au départ.
set -u
BASE=http://localhost:8080
OK=0; KO=0

# verifie <libelle> <attendu> <obtenu> [extrait]
verifie() {
  if [ "$2" = "$3" ]; then
    printf '  \033[32mOK\033[0m   %-58s %s\n' "$1" "$3"
    OK=$((OK+1))
  else
    printf '  \033[31mECHEC\033[0m %-58s attendu %s, obtenu %s\n' "$1" "$2" "$3"
    [ $# -ge 4 ] && echo "         $4"
    KO=$((KO+1))
  fi
}

# appel <METHODE> <chemin> <token|-> <corps|-> ; renvoie "code<TAB>corps"
appel() {
  local m=$1 p=$2 t=$3 b=$4 args=()
  args=(-s -w '\n%{http_code}' -X "$m" "$BASE$p")
  [ "$t" != "-" ] && args+=(-H "Authorization: Bearer $t")
  [ "$b" != "-" ] && args+=(-H 'Content-Type: application/json' -d "$b")
  local out code body
  out=$(curl "${args[@]}")
  code=$(printf '%s' "$out" | tail -n1)
  body=$(printf '%s' "$out" | sed '$d')
  printf '%s\t%s' "$code" "$body"
}
code() { printf '%s' "$1" | cut -f1; }
body() { printf '%s' "$1" | cut -f2-; }
champ() { printf '%s' "$1" | python3 -c "import sys,json;d=json.load(sys.stdin, parse_float=str);print(eval('d'+sys.argv[1]))" "$2" 2>/dev/null; }

echo
echo "═══ 1. AUTHENTIFICATION ═══"
SUFFIXE=$RANDOM
r=$(appel POST /api/auth/register - "{\"fullName\":\"Jean Client\",\"email\":\"client$SUFFIXE@example.com\",\"password\":\"motdepasse123\"}")
verifie "Inscription USER" 201 "$(code "$r")"
verifie "  nom complet renvoyé" "Jean Client" "$(champ "$(body "$r")" "['user']['fullName']")"
USER_TOKEN=$(champ "$(body "$r")" "['token']")
USER_ROLE=$(champ "$(body "$r")" "['user']['role']")
verifie "Rôle forcé à USER à l'inscription" "USER" "$USER_ROLE"

r=$(appel POST /api/auth/register - "{\"fullName\":\"Jean Client\",\"email\":\"client$SUFFIXE@example.com\",\"password\":\"motdepasse123\"}")
verifie "Inscription avec email déjà pris" 409 "$(code "$r")"
verifie "  code d'erreur" "EMAIL_ALREADY_USED" "$(champ "$(body "$r")" "['error']")"

r=$(appel POST /api/auth/register - '{"fullName":"","email":"pas-un-email","password":"court"}')
verifie "Inscription avec données invalides" 400 "$(code "$r")"
NB_DETAILS=$(champ "$(body "$r")" "['details'].__len__()")
verifie "  champs fautifs listés dans details" "4" "$NB_DETAILS" "$(body "$r")"

r=$(appel POST /api/auth/register - '{"email":"sansnom@example.com","password":"motdepasse123"}')
verifie "Inscription sans nom complet" 400 "$(code "$r")"

r=$(appel POST /api/auth/login - "{\"email\":\"client$SUFFIXE@example.com\",\"password\":\"faux\"}")
verifie "Connexion avec mauvais mot de passe" 401 "$(code "$r")"
verifie "  message ne révèle pas si l'email existe" "Email ou mot de passe incorrect" "$(champ "$(body "$r")" "['message']")"

r=$(appel POST /api/auth/login - '{"email":"admin@example.com","password":"admin12345"}')
verifie "Connexion ADMIN (compte créé au démarrage)" 200 "$(code "$r")"
ADMIN_TOKEN=$(champ "$(body "$r")" "['token']")
verifie "  rôle ADMIN" "ADMIN" "$(champ "$(body "$r")" "['user']['role']")"

r=$(appel POST /api/auth/register - '{"fullName":"Jean Faible","email":"faible'$SUFFIXE'@example.com","password":"motdepasse"}')
verifie "Mot de passe trop courant refusé" 400 "$(code "$r")"
verifie "  champ signalé" "password" "$(champ "$(body "$r")" "['details'][0]['field']")"

r=$(appel POST /api/auth/register - '{"fullName":"Boris Martin","email":"boris'$SUFFIXE'@example.com","password":"boris'$SUFFIXE'"}')
verifie "Mot de passe dérivé de l'email refusé" 400 "$(code "$r")"

echo
echo "═══ 2. PRODUITS ═══"
r=$(appel POST /api/products "$ADMIN_TOKEN" '{"name":"Clavier mécanique","description":"87 touches","price":49.90,"stock":10}')
verifie "Création produit par l'ADMIN" 201 "$(code "$r")"
PID=$(champ "$(body "$r")" "['id']")

r=$(appel POST /api/products "$USER_TOKEN" '{"name":"Interdit","description":"x","price":1.00,"stock":1}')
verifie "Création produit par un USER" 403 "$(code "$r")"
verifie "  code d'erreur" "FORBIDDEN" "$(champ "$(body "$r")" "['error']")"

r=$(appel POST /api/products - '{"name":"Interdit","description":"x","price":1.00,"stock":1}')
verifie "Création produit sans jeton" 401 "$(code "$r")"
verifie "  code d'erreur" "UNAUTHENTICATED" "$(champ "$(body "$r")" "['error']")"

r=$(appel POST /api/products "$ADMIN_TOKEN" '{"name":"","price":-5,"stock":-1}')
verifie "Création produit avec données invalides" 400 "$(code "$r")"

appel POST /api/products "$ADMIN_TOKEN" '{"name":"Souris sans fil","description":"x","price":19.90,"stock":4}' >/dev/null
appel POST /api/products "$ADMIN_TOKEN" '{"name":"Écran 27 pouces","description":"x","price":199.00,"stock":6}' >/dev/null

r=$(appel GET "/api/products?page=0&size=12" - -)
verifie "Catalogue public sans jeton" 200 "$(code "$r")"
verifie "  pagination présente" "0" "$(champ "$(body "$r")" "['page']")"

r=$(appel GET "/api/products?search=clavier" - -)
verifie "Recherche par nom, insensible à la casse" "1" "$(champ "$(body "$r")" "['totalElements']")"

r=$(appel GET "/api/products?minPrice=20&maxPrice=100" - -)
verifie "Filtre de prix 20-100" "1" "$(champ "$(body "$r")" "['totalElements']")"

r=$(appel GET "/api/products?search=e&minPrice=100" - -)
verifie "Recherche + filtre combinés" "1" "$(champ "$(body "$r")" "['totalElements']")"

r=$(appel GET "/api/products?size=100000" - -)
verifie "Taille de page plafonnée" "100" "$(champ "$(body "$r")" "['size']")"

r=$(appel PUT "/api/products/$PID" "$ADMIN_TOKEN" '{"name":"Clavier mécanique RGB","description":"87 touches","price":59.90,"stock":10}')
verifie "Modification par l'ADMIN" 200 "$(code "$r")"

r=$(appel GET "/api/products/999999" - -)
verifie "Produit inexistant" 404 "$(code "$r")"

echo
echo "═══ 3. COMMANDES ═══"
r=$(appel POST /api/orders "$USER_TOKEN" "{\"items\":[{\"productId\":$PID,\"quantity\":2}]}")
verifie "Passer une commande" 201 "$(code "$r")"
OID=$(champ "$(body "$r")" "['id']")
verifie "  statut initial" "EN_ATTENTE" "$(champ "$(body "$r")" "['status']")"
verifie "  total calculé (2 x 59,90)" "119.80" "$(champ "$(body "$r")" "['total']")"

r=$(appel GET "/api/products/$PID" - -)
verifie "  stock décrémenté (10 - 2)" "8" "$(champ "$(body "$r")" "['stock']")"

r=$(appel POST /api/orders "$USER_TOKEN" "{\"items\":[{\"productId\":$PID,\"quantity\":99999}]}")
verifie "Commande au stock insuffisant" 409 "$(code "$r")"
verifie "  code d'erreur" "INSUFFICIENT_STOCK" "$(champ "$(body "$r")" "['error']")"
echo "         message : $(champ "$(body "$r")" "['message']")"

r=$(appel GET "/api/products/$PID" - -)
verifie "  stock inchangé après le refus" "8" "$(champ "$(body "$r")" "['stock']")"

r=$(appel POST /api/orders "$USER_TOKEN" "{\"items\":[{\"productId\":$PID,\"quantity\":1},{\"productId\":999999,\"quantity\":1}]}")
verifie "Commande avec un produit inexistant" 404 "$(code "$r")"
r=$(appel GET "/api/products/$PID" - -)
verifie "  rien décrémenté (tout ou rien)" "8" "$(champ "$(body "$r")" "['stock']")"

r=$(appel POST /api/orders "$USER_TOKEN" '{"items":[]}')
verifie "Commande au panier vide" 400 "$(code "$r")"

r=$(appel POST /api/orders "$USER_TOKEN" "{\"items\":[{\"productId\":$PID,\"quantity\":0}]}")
verifie "Commande avec quantité 0" 400 "$(code "$r")"

r=$(appel POST /api/orders - "{\"items\":[{\"productId\":$PID,\"quantity\":1}]}")
verifie "Commande sans jeton" 401 "$(code "$r")"

echo
echo "═══ 4. VISIBILITÉ ═══"
r=$(appel POST /api/auth/register - "{\"fullName\":\"Awa Diallo\",\"email\":\"autre$SUFFIXE@example.com\",\"password\":\"motdepasse123\"}")
AUTRE_TOKEN=$(champ "$(body "$r")" "['token']")

r=$(appel GET "/api/orders/$OID" "$USER_TOKEN" -)
verifie "Le propriétaire lit sa commande" 200 "$(code "$r")"

r=$(appel GET "/api/orders/$OID" "$AUTRE_TOKEN" -)
verifie "Un autre USER reçoit 404 (et non 403)" 404 "$(code "$r")"

r=$(appel GET "/api/orders/$OID" "$ADMIN_TOKEN" -)
verifie "L'ADMIN lit la commande d'autrui" 200 "$(code "$r")"
verifie "  nom du client visible par l'ADMIN" "Jean Client" "$(champ "$(body "$r")" "['userFullName']")"

r=$(appel GET /api/orders "$AUTRE_TOKEN" -)
verifie "Liste du second USER vide" "0" "$(champ "$(body "$r")" "['totalElements']")"

r=$(appel GET /api/orders "$USER_TOKEN" -)
verifie "Liste du propriétaire" "1" "$(champ "$(body "$r")" "['totalElements']")"

r=$(appel GET /api/orders "$ADMIN_TOKEN" -)
NB_ADMIN=$(champ "$(body "$r")" "['totalElements']")
[ "$NB_ADMIN" -ge 1 ] && verifie "L'ADMIN voit toutes les commandes" "$NB_ADMIN" "$NB_ADMIN" || verifie "L'ADMIN voit toutes les commandes" ">=1" "$NB_ADMIN"

echo
echo "═══ 5. ANNULATION ═══"
r=$(appel PATCH "/api/orders/$OID/cancel" "$AUTRE_TOKEN" -)
verifie "Annulation par un autre USER" 404 "$(code "$r")"

r=$(appel PATCH "/api/orders/$OID/cancel" "$USER_TOKEN" -)
verifie "Annulation par le propriétaire" 200 "$(code "$r")"
verifie "  statut" "ANNULEE" "$(champ "$(body "$r")" "['status']")"

r=$(appel GET "/api/products/$PID" - -)
verifie "  stock remis en vente (8 + 2)" "10" "$(champ "$(body "$r")" "['stock']")"

r=$(appel PATCH "/api/orders/$OID/cancel" "$USER_TOKEN" -)
verifie "Seconde annulation refusée" 409 "$(code "$r")"
verifie "  code d'erreur" "INVALID_ORDER_STATE" "$(champ "$(body "$r")" "['error']")"

r=$(appel GET "/api/products/$PID" - -)
verifie "  stock non recrédité deux fois" "10" "$(champ "$(body "$r")" "['stock']")"

echo
echo "═══ 6. SUPPRESSION PRODUIT ═══"
r=$(appel DELETE "/api/products/$PID" "$ADMIN_TOKEN" -)
verifie "Suppression d'un produit déjà commandé" 409 "$(code "$r")"
verifie "  code d'erreur" "PRODUCT_IN_USE" "$(champ "$(body "$r")" "['error']")"

r=$(appel POST /api/products "$ADMIN_TOKEN" '{"name":"Jamais commandé","description":"x","price":5.00,"stock":1}')
LIBRE=$(champ "$(body "$r")" "['id']")
r=$(appel DELETE "/api/products/$LIBRE" "$ADMIN_TOKEN" -)
verifie "Suppression d'un produit jamais commandé" 204 "$(code "$r")"

echo
echo "═══ 7. JETON ═══"
r=$(appel GET /api/orders "jeton.bidon.invalide" -)
verifie "Jeton malformé" 401 "$(code "$r")"
EXPIRE="eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJjbGllbnRAZXhhbXBsZS5jb20iLCJleHAiOjF9.AAAA"
r=$(appel GET /api/orders "$EXPIRE" -)
verifie "Jeton expiré / signature invalide" 401 "$(code "$r")"

echo
echo "═══ 8. LIMITATION DES TENTATIVES ═══"
# Les connexions réussies remettant le compteur à zéro, on enchaîne des échecs.
DERNIER=""
for i in $(seq 1 11); do
  DERNIER=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$BASE/api/auth/login" \
    -H 'Content-Type: application/json' -d '{"email":"force-brute@example.com","password":"faux"}')
done
verifie "11e tentative ratée bloquée" 429 "$DERNIER"
RA=$(curl -s -D - -o /dev/null -X POST "$BASE/api/auth/login" -H 'Content-Type: application/json' \
  -d '{"email":"force-brute@example.com","password":"faux"}' | grep -ci "^retry-after")
verifie "  en-tête Retry-After présent" "1" "$RA"

echo
echo "═══ 9. DOCUMENTATION ═══"
C=$(curl -s -o /dev/null -w '%{http_code}' -L "$BASE/swagger-ui.html")
verifie "Swagger UI accessible" 200 "$C"
C=$(curl -s -o /dev/null -w '%{http_code}' "$BASE/v3/api-docs")
verifie "Spécification OpenAPI accessible" 200 "$C"
C=$(curl -s -o /dev/null -w '%{http_code}' "$BASE/actuator/health")
verifie "Sonde de santé accessible" 200 "$C"

echo
echo "────────────────────────────────────────"
printf 'Résultat : \033[32m%d réussis\033[0m, \033[31m%d échecs\033[0m\n' "$OK" "$KO"
exit $([ "$KO" -eq 0 ] && echo 0 || echo 1)
