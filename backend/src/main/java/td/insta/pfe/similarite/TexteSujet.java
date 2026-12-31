package td.insta.pfe.similarite;

/**
 * Ce qu'on compare d'un sujet (US-57). La clé distingue un sujet en base d'une ligne d'un fichier Excel ;
 * deux textes de même clé sont le même sujet. Le domaine et les technologies n'y sont pas : deux sujets
 * différents ont souvent les mêmes.
 */
public record TexteSujet(String cle, String titre, String description, String objectifs) {
}
