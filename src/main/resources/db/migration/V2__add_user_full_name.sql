-- Ajout du nom complet sur les comptes utilisateurs.
--
-- V1 est déjà appliquée : on ne la modifie pas, on ajoute une migration.
-- Flyway refuserait d'ailleurs de rejouer un fichier dont la somme de
-- contrôle a changé.

-- En trois temps, car la colonne est obligatoire et la table peut déjà
-- contenir des lignes : ajouter en nullable, remplir, puis contraindre.
ALTER TABLE users ADD COLUMN full_name VARCHAR(120);

-- Les comptes existants reçoivent la partie gauche de leur email, faute de
-- mieux. Ils resteront modifiables par leur propriétaire le jour où une
-- page de profil existera.
UPDATE users SET full_name = split_part(email, '@', 1) WHERE full_name IS NULL;

ALTER TABLE users ALTER COLUMN full_name SET NOT NULL;

-- Garde-fou : un nom vide ou réduit à des espaces n'a pas de sens.
ALTER TABLE users ADD CONSTRAINT ck_users_full_name CHECK (length(btrim(full_name)) >= 2);
