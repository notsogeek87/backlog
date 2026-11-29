# Guide — Ajouter et suivre un livre

**Pour qui / pourquoi** : utilisateur·rice de l'onglet **Livres**.

1. Onglet **Livres** → 🔍 → saisir un titre, un auteur ou un ISBN (`9782070368228`).
2. Appuyer sur **+** : le livre est ajouté en « À lire ». Si c'est déjà le cas : « Ce livre est déjà dans ton backlog » avec un bouton **Ouvrir**.
3. Dans la grille, appuyer sur le badge de statut pour passer à *En cours*, *Lu* ou *Abandonné* ; ou ouvrir la fiche (**Commencer la lecture**, ★, ♥).
4. La fiche liste les **autres éditions** de l'œuvre ; chacune s'ajoute séparément.
5. Réglages → Données : **Exporter / Importer en CSV** et **Export automatique** couvrent jeux et livres dans un même fichier (voir [API](../api/books.md)).

La recherche demande une connexion ; les livres ajoutés restent consultables hors ligne.

## Découvrir
Onglet **Découvrir** → pastille **Livres** : tendances de la semaine et grands genres (science-fiction, fantasy, policier, romance, classiques). **+** ajoute un livre en « À lire ».

## Partager
- Onglet **Livres** → icône partage : *Ma librairie* (jeux, films & séries et livres, un onglet chacun) ou *Uniquement cet onglet* (tes livres, classés par ta note).
- Fiche d'un livre → icône partage : un lien pour ce livre seul (couverture, statut, étoiles).

## Babelio

- **Ajouter à ta bibliothèque Babelio.** Dans Backlog, ouvre la fiche du livre et touche **Ouvrir dans Babelio**. Backlog ouvre la fiche directement si Wikidata relie l’ISBN de l’édition à un identifiant Babelio unique, sur l’édition ou sur l’œuvre. Sinon, il ouvre la recherche Babelio par ISBN ou, à défaut, par titre et auteur. Confirme l’ajout sur Babelio.

- **Rechercher et ajouter un livre.** Dans **Livres → Catalogue**, saisis un titre ou un ISBN et touche **Rechercher sur Babelio**. Depuis la fiche Babelio, partage le lien vers **Backlog**. Vérifie l’édition dans les résultats du catalogue Backlog et touche **+** pour l’ajouter.
- **Importer ta bibliothèque.** Sur le site Babelio, ouvre **Paramètres → Exporter ma bibliothèque**. Dans Backlog, choisis **Réglages → Données → Importer un CSV** et sélectionne le fichier téléchargé. Backlog récupère les livres présents dans le fichier, leur statut et leur note, arrondie à l’étoile entière. Les doublons sont ignorés.
