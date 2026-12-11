-- Schéma initial : utilisateurs, produits, commandes et lignes de commande.
-- Hibernate est en ddl-auto=validate : ce fichier est la seule source du schéma.

CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(180) NOT NULL,
    password      VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('USER', 'ADMIN'))
);

CREATE TABLE products (
    id            BIGSERIAL PRIMARY KEY,
    name          VARCHAR(180)   NOT NULL,
    description   VARCHAR(2000),
    -- NUMERIC et pas un type flottant : un prix ne doit jamais être arrondi.
    price         NUMERIC(12, 2) NOT NULL,
    stock         INTEGER        NOT NULL,
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_products_price CHECK (price >= 0),
    -- Dernier garde-fou si jamais la vérification applicative était contournée.
    CONSTRAINT ck_products_stock CHECK (stock >= 0)
);

-- La recherche se fait en insensible à la casse : l'index porte donc sur lower(name).
CREATE INDEX idx_products_name_lower ON products (lower(name));

CREATE TABLE orders (
    id            BIGSERIAL PRIMARY KEY,
    user_id       BIGINT         NOT NULL,
    status        VARCHAR(20)    NOT NULL,
    total         NUMERIC(12, 2) NOT NULL,
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT fk_orders_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_orders_status CHECK (status IN ('EN_ATTENTE', 'PAYEE', 'ANNULEE')),
    CONSTRAINT ck_orders_total CHECK (total >= 0)
);

-- Un USER ne lit que ses commandes : ce filtre est systématique, donc indexé.
CREATE INDEX idx_orders_user_id ON orders (user_id);

CREATE TABLE order_items (
    id            BIGSERIAL PRIMARY KEY,
    order_id      BIGINT         NOT NULL,
    product_id    BIGINT         NOT NULL,
    quantity      INTEGER        NOT NULL,
    -- Prix figé au moment de la commande : si le produit change de prix
    -- plus tard, l'historique de la commande reste exact.
    unit_price    NUMERIC(12, 2) NOT NULL,
    CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
    -- RESTRICT : on interdit de supprimer un produit déjà commandé.
    CONSTRAINT fk_order_items_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE RESTRICT,
    CONSTRAINT ck_order_items_quantity CHECK (quantity > 0),
    CONSTRAINT ck_order_items_unit_price CHECK (unit_price >= 0),
    -- Un produit n'apparaît qu'une fois par commande : les quantités sont
    -- regroupées en amont, ce qui évite deux décréments sur la même ligne.
    CONSTRAINT uk_order_items_order_product UNIQUE (order_id, product_id)
);

CREATE INDEX idx_order_items_order_id ON order_items (order_id);
