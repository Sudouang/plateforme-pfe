-- US-37 : date de la dernière connexion réussie de chaque compte, pour le tableau de bord
-- d'utilisation de l'administrateur ; vide tant que le compte ne s'est jamais connecté.
ALTER TABLE utilisateur ADD COLUMN derniere_connexion TIMESTAMP WITH TIME ZONE;
