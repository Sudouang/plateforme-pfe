package td.insta.pfe.projet;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import td.insta.pfe.structure.Filiere;

public interface ProjetRepository extends JpaRepository<Projet, Long> {

    @EntityGraph(attributePaths = {"sujet", "encadrant"})
    Optional<Projet> findByGroupeId(Long groupeId);

    /** Projets d'une filière pour une année, avec sujet et encadrant (jalons, US-26). */
    @Query("select p from Projet p join fetch p.sujet join fetch p.encadrant join fetch p.groupe g"
            + " where g.filiere.id = :filiereId and g.annee.id = :anneeId")
    List<Projet> deLaFiliere(@Param("filiereId") Long filiereId, @Param("anneeId") Long anneeId);

    /** Projets de plusieurs filières pour une année, avec sujet et encadrant (avancement, US-31). */
    @Query("select p from Projet p join fetch p.sujet join fetch p.encadrant join fetch p.groupe g"
            + " join fetch g.filiere where g.filiere.id in :filieres and g.annee.id = :anneeId")
    List<Projet> desFilieres(@Param("filieres") Collection<Long> filieres, @Param("anneeId") Long anneeId);

    /** Projets qu'un encadrant suit pendant une année. */
    @Query("select p from Projet p join fetch p.sujet join fetch p.groupe g join fetch g.filiere"
            + " where p.encadrant.id = :encadrantId and g.annee.id = :anneeId")
    List<Projet> encadresPar(@Param("encadrantId") Long encadrantId, @Param("anneeId") Long anneeId);

    /** Nombre de projets de chaque filière : [filiereId, projets]. */
    @Query("select p.groupe.filiere.id, count(p) from Projet p where p.groupe.annee.id = :anneeId"
            + " group by p.groupe.filiere.id")
    List<Object[]> parFiliere(@Param("anneeId") Long anneeId);

    /** Les filières qui ont au moins un projet dans cet état pendant l'année (US-54). */
    @Query("select distinct f from Projet p join p.groupe g join g.filiere f"
            + " where g.annee.id = :anneeId and p.etat = :etat order by f.code")
    List<Filiere> filieres(@Param("anneeId") Long anneeId, @Param("etat") EtatProjet etat);

    /** Nombre de projets que suit chaque encadrant, toutes filières : [encadrantId, projets] (US-36). */
    @Query("select p.encadrant.id, count(p) from Projet p where p.groupe.annee.id = :anneeId"
            + " group by p.encadrant.id")
    List<Object[]> parEncadrant(@Param("anneeId") Long anneeId);

    /** US-80 : ce groupe reprend-il un projet d'une année passée ? */
    boolean existsByGroupeIdAndReprisLeIsNotNull(Long groupeId);

    /** US-80 : les étudiants qui reprennent un projet cette année : [filiereId, etudiantId]. */
    @Query("select g.filiere.id, m.etudiant.id from Projet p join p.groupe g join g.membres m"
            + " where g.annee.id = :anneeId and p.reprisLe is not null")
    List<Object[]> etudiantsRepris(@Param("anneeId") Long anneeId);

    /** US-80 : nombre de projets repris cette année par encadrant : [encadrantId, projets]. */
    @Query("select p.encadrant.id, count(p) from Projet p"
            + " where p.groupe.annee.id = :anneeId and p.reprisLe is not null group by p.encadrant.id")
    List<Object[]> reprisParEncadrant(@Param("anneeId") Long anneeId);

    /** US-80 : les sujets de cet encadrant qui sont des copies de reprise : [sujetId, année d'origine]. */
    @Query("select p.sujet.id, p.anneeOrigine from Projet p"
            + " where p.sujet.auteur.id = :auteurId and p.reprisLe is not null")
    List<Object[]> copiesDe(@Param("auteurId") Long auteurId);

    Optional<Projet> findBySujetIdAndReprisLeIsNotNull(Long sujetId);

    /** US-57 : les sujets qu'un projet a réalisés, toutes années confondues. */
    @Query("select p.sujet.id from Projet p")
    Set<Long> sujetsRealises();

    /** US-80 : cet étudiant fait-il partie du groupe qui réalise ce sujet ? */
    @Query("select count(p) > 0 from Projet p join p.groupe.membres m"
            + " where p.sujet.id = :sujetId and m.etudiant.id = :etudiantId")
    boolean realisePar(@Param("sujetId") Long sujetId, @Param("etudiantId") Long etudiantId);

    /**
     * US-80 : les projets de ces filières, commencés dans une année d'avant cette date et sans résultat
     * publié, l'année la plus récente d'abord.
     */
    @Query("select p from Projet p join fetch p.sujet join fetch p.encadrant join fetch p.groupe g"
            + " join fetch g.filiere join fetch g.annee a"
            + " where g.filiere.id in :filieres and a.dateDebut < :debut and not exists (select v.id"
            + " from ValidationNotes v where v.soutenance.projet = p and v.active = true and v.publieeLe is not null)"
            + " order by a.dateDebut desc, p.id")
    List<Projet> nonSoutenusAvant(@Param("filieres") Collection<Long> filieres, @Param("debut") LocalDate debut);

    /** US-80 : les projets de cet étudiant dans cette filière avant cette date, le plus récent d'abord. */
    @Query("select p from Projet p join fetch p.groupe g join fetch g.annee a join g.membres m"
            + " where m.etudiant.id = :etudiantId and g.filiere.id = :filiereId and a.dateDebut < :debut"
            + " order by a.dateDebut desc")
    List<Projet> passesDe(@Param("etudiantId") Long etudiantId, @Param("filiereId") Long filiereId,
            @Param("debut") LocalDate debut);

    /**
     * US-80 : les projets d'avant cette date des étudiants de ces filières, dans leur filière actuelle, les plus
     * récents d'abord : [etudiantId, filiereId, année, titre, résultats publiés (0 ou plus)].
     */
    @Query("select e.id, g.filiere.id, a.libelle, s.titre, (select count(v.id) from ValidationNotes v"
            + " where v.soutenance.projet = p and v.active = true and v.publieeLe is not null)"
            + " from Projet p join p.sujet s join p.groupe g join g.annee a join g.membres m"
            + " join ProfilEtudiant e on e.id = m.etudiant.id and e.filiere.id = g.filiere.id"
            + " where g.filiere.id in :filieres and a.dateDebut < :debut order by a.dateDebut desc, p.id desc")
    List<Object[]> passesDesEtudiants(@Param("filieres") Collection<Long> filieres, @Param("debut") LocalDate debut);

    /** US-80 : les résultats de ce projet sont-ils publiés ? */
    @Query("select count(v) > 0 from ValidationNotes v"
            + " where v.soutenance.projet.id = :projetId and v.active = true and v.publieeLe is not null")
    boolean resultatsPublies(@Param("projetId") Long projetId);

    /** US-80 : les projets repris cette année dans ces filières, les derniers repris d'abord. */
    @Query("select p from Projet p join fetch p.sujet join fetch p.encadrant join fetch p.reprisPar"
            + " join fetch p.groupe g join fetch g.filiere"
            + " where g.filiere.id in :filieres and g.annee.id = :anneeId and p.reprisLe is not null"
            + " order by p.reprisLe desc, p.id desc")
    List<Projet> repris(@Param("filieres") Collection<Long> filieres, @Param("anneeId") Long anneeId);

    /** Vrai si le groupe a déposé au moins un livrable pour ce projet (US-27). */
    @Query("select count(l) > 0 from Livrable l where l.projet.id = :projetId")
    boolean aDesLivrables(@Param("projetId") Long projetId);
}
