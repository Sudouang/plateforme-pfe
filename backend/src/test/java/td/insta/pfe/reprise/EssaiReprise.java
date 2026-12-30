package td.insta.pfe.reprise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneesArchivees;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.compte.ProfilEnseignant;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilExterne;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.PlanningsEssai;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.voeu.CalendrierVoeux;

/** Une année passée avec un projet, « Capteurs », et l'année active : les données des tests de l'US-80. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
abstract class EssaiReprise {

    static final String REPRISES = "/api/reprises";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager em;

    @Autowired
    SujetRepository sujets;

    @Autowired
    ApplicationEvents evenements;

    Utilisateur brahim;
    Utilisateur admin;
    Utilisateur idriss;
    Utilisateur kaltouma;
    Utilisateur abdel;
    Utilisateur fatime;
    Utilisateur hawa;
    Utilisateur moussa;
    Departement gi;
    Filiere rt;
    Filiere ig;
    AnneeUniversitaire ancienne;
    AnneeUniversitaire active;
    Projet capteurs;

    @BeforeEach
    void preparer() {
        brahim = compte("Oumar", "Brahim", Role.RESPONSABLE);
        admin = compte("Admin", "Fictif", Role.ADMINISTRATEUR);
        gi = garder(new Departement("GI", "Génie informatique"));
        idriss = enseignant("Saleh", "Idriss", 1);
        kaltouma = enseignant("Djibrine", "Kaltouma", 1);
        rt = garder(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, brahim));
        ig = garder(new Filiere("IG", "Informatique de gestion", Niveau.LICENCE, gi, null));
        abdel = etudiant("Mahamat", "Abdel");
        fatime = etudiant("Ali", "Fatimé");
        hawa = etudiant("Ahmat", "Hawa");
        moussa = etudiant("Hassan", "Moussa");
        ancienne = annee("2081-2082", -400);
        active = annee("2082-2083", -30);
        AnneesArchivees.rendreActive(em, jdbc, active, true);
        capteurs = projet(ancienne, "Capteurs", idriss, abdel, fatime);
    }

    // ---------- Aides ----------

    /** Tout ce que l'année contient dans les tables touchées par une reprise, ligne par ligne. */
    Map<String, List<Map<String, Object>>> contenuDe(AnneeUniversitaire a) {
        em.flush();
        String groupes = "(select id from groupe where annee_id = " + a.getId() + ")";
        String sujets = "(select id from sujet where annee_id = " + a.getId() + ")";
        String projets = "(select id from projet where groupe_id in " + groupes + ")";
        return Stream.of("annee_universitaire where id = " + a.getId(), "groupe where annee_id = " + a.getId(),
                "membre_groupe where groupe_id in " + groupes, "sujet where annee_id = " + a.getId(),
                "sujet_filiere where sujet_id in " + sujets, "sujet_technologie where sujet_id in " + sujets,
                "projet where groupe_id in " + groupes, "soutenance where projet_id in " + projets,
                "planning where annee_id = " + a.getId())
                .collect(Collectors.toMap(t -> t, t -> jdbc.queryForList("select * from " + t)));
    }

    List<String> journal() {
        em.flush();
        return jdbc.query("select * from journal_action order by id", (r, i) -> String.join(" | ",
                r.getString("action"), r.getString("filieres"), r.getString("objet"), r.getString("detail")));
    }

    ResultActions preparer(Projet p) throws Exception {
        return appeler(brahim, get(REPRISES + "/" + p.getId())).andExpect(status().isOk());
    }

    ResultActions reprendre(Projet p, Utilisateur encadrant, List<String> confirmations,
            Utilisateur... etudiants) throws Exception {
        return appeler(brahim, json(post(REPRISES + "/" + p.getId()), "{\"etudiants\":"
                + Arrays.stream(etudiants).map(Utilisateur::getId).toList() + ",\"encadrantId\":"
                + (encadrant == null ? null : encadrant.getId()) + ",\"confirmations\":"
                + confirmations.stream().map(c -> "\"" + c + "\"").toList() + "}"));
    }

    ResultActions appeler(Utilisateur u, AbstractMockHttpServletRequestBuilder<?> requete) throws Exception {
        em.flush();
        em.clear();
        return mockMvc.perform(requete.with(jwt()
                .jwt(j -> j.subject(u.getId().toString()).claim("role", u.getRole().name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()))));
    }

    static AbstractMockHttpServletRequestBuilder<?> json(AbstractMockHttpServletRequestBuilder<?> requete,
            String corps) {
        return requete.contentType(MediaType.APPLICATION_JSON).content(corps);
    }

    Projet projetDe(Utilisateur etudiant, AnneeUniversitaire annee) {
        em.flush();
        em.clear();
        return em.createQuery("select p from Projet p join p.groupe.membres m where m.etudiant.id = :e"
                + " and p.groupe.annee.id = :a", Projet.class).setParameter("e", etudiant.getId())
                .setParameter("a", annee.getId()).getSingleResult();
    }

    Projet projet(AnneeUniversitaire annee, String titre, Utilisateur encadrant, Utilisateur... etudiants) {
        Sujet s = new Sujet(ref(encadrant), ref(annee), new Sujet.Contenu(titre, "Une description", "Des objectifs",
                null, "Réseaux", etudiants.length, List.of(ref(rt)), List.of("Linux")));
        s.soumettre();
        s.valider(ref(brahim));
        Groupe g = Groupe.repris(ref(annee), ref(rt), Arrays.stream(etudiants).map(this::ref).toList());
        return garder(new Projet(garder(g), garder(s)));
    }

    Long valide(String titre, Utilisateur auteur) {
        Sujet s = new Sujet(ref(auteur), ref(active), new Sujet.Contenu(titre, "Une description", "Des objectifs",
                null, "Réseaux", 1, List.of(ref(rt)), List.of()));
        s.soumettre();
        s.valider(ref(brahim));
        return garder(s).getId();
    }

    void voeux(Long sujet) {
        assertThat(sujet).isNotNull();
        garder(new CalendrierVoeux(ref(rt), ref(active), Fuseau.aujourdhui().plusDays(5), ref(brahim)));
    }

    Long soutenance(boolean publiee) {
        PlanningsEssai.uneSoutenance(em, ref(rt), ref(ancienne), em.find(Projet.class, capteurs.getId()), ref(admin),
                publiee);
        return jdbc.queryForObject("select id from soutenance where projet_id = ?", Long.class, capteurs.getId());
    }

    /** Une seule note, celle de l'encadrant, sur un critère. */
    void noter(Long soutenance) {
        jdbc.update("insert into grille_evaluation (filiere_id, annee_id, auteur_id) values (?, ?, ?)", rt.getId(),
                ancienne.getId(), brahim.getId());
        jdbc.update("insert into critere (grille_id, libelle, libelle_normalise, ponderation, ordre)"
                + " values ((select max(id) from grille_evaluation), 'Oral', 'oral', 100, 1)");
        jdbc.update("insert into note (membre_jury_id, critere_id, valeur, date_modification) values"
                + " ((select min(id) from membre_jury where soutenance_id = ?), (select max(id) from critere), 12,"
                + " current_timestamp)", soutenance);
    }

    void idrissSansLimite() {
        jdbc.update("update profil_enseignant set capacite_encadrement = 9 where utilisateur_id = ?", idriss.getId());
    }

    AnneeUniversitaire annee(String libelle, int debutDansJours) {
        LocalDate debut = Fuseau.aujourdhui().plusDays(debutDansJours);
        return garder(new AnneeUniversitaire(libelle, debut, debut.plusDays(300)));
    }

    Utilisateur enseignant(String nom, String prenom, int capacite) {
        Utilisateur u = compte(nom, prenom, Role.ENSEIGNANT);
        garder(new ProfilEnseignant(u, "Maître-assistant", gi, capacite));
        return u;
    }

    Utilisateur externe(String nom, String prenom, String entreprise) {
        Utilisateur u = compte(nom, prenom, Role.ENCADRANT_EXTERNE);
        garder(new ProfilExterne(u, entreprise, null));
        return u;
    }

    Utilisateur etudiant(String nom, String prenom) {
        Utilisateur u = compte(nom, prenom, Role.ETUDIANT);
        garder(new ProfilEtudiant(u, "RT-" + prenom, rt));
        return u;
    }

    Utilisateur compte(String nom, String prenom, Role role) {
        return garder(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", role));
    }

    Utilisateur ref(Utilisateur u) {
        return em.find(Utilisateur.class, u.getId());
    }

    Filiere ref(Filiere f) {
        return em.find(Filiere.class, f.getId());
    }

    AnneeUniversitaire ref(AnneeUniversitaire a) {
        return em.find(AnneeUniversitaire.class, a.getId());
    }

    <T> T garder(T entite) {
        em.persist(entite);
        em.flush();
        return entite;
    }

    /** Les résultats du projet sont publiés, et son année est archivée : il est soutenu. */
    void publierLesResultats(Projet p, AnneeUniversitaire annee) {
        PlanningsEssai.uneSoutenance(em, ref(rt), ref(annee), em.find(Projet.class, p.getId()), ref(admin), true);
        jdbc.update("insert into validation_notes (soutenance_id, note_finale, validee_le, validee_par_id, active,"
                + " publiee_le, publiee_par_id) values ((select id from soutenance where projet_id = ?), 8,"
                + " current_timestamp, ?, true, current_timestamp, ?)", p.getId(), admin.getId(), admin.getId());
    }
}
