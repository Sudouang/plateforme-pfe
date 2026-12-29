package td.insta.pfe.demo;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.compte.ProfilEnseignant;
import td.insta.pfe.compte.ProfilEnseignantRepository;
import td.insta.pfe.profil.Specialite;
import td.insta.pfe.profil.SpecialiteRepository;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.compte.ProfilExterne;
import td.insta.pfe.compte.ProfilExterneRepository;
import td.insta.pfe.evaluation.GrilleEvaluation;
import td.insta.pfe.evaluation.GrilleEvaluationRepository;
import td.insta.pfe.evaluation.LigneGrille;
import td.insta.pfe.soutenance.Salle;
import td.insta.pfe.soutenance.SalleRepository;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Données fictives pour le développement et les démonstrations (US-07, BNF-11) :
 * 3 départements, 6 filières, 15 enseignants (dont 6 responsables de filière),
 * 60 étudiants, 2 encadrants externes (US-19), 4 salles de soutenance (US-38), une grille
 * d'évaluation (US-49) et l'année 2025-2026.
 *
 * <p>Ne s'exécute que si {@code DEMO_PASSWORD} est défini : tous les comptes fictifs
 * reçoivent ce mot de passe, pour pouvoir se connecter sous chaque rôle. Rien ne doit
 * ressembler à des données réelles : les adresses sont en {@code @insta.example} (domaine
 * réservé, RFC 2606 : aucun e-mail ne peut y être remis) et les matricules commencent par
 * {@code FICT-}. Aucun e-mail d'activation n'est envoyé. Les noms combinent des listes de
 * prénoms et de noms courants, dans un ordre mélangé mais fixe : toujours les mêmes d'une
 * exécution à l'autre, sans générateur aléatoire (inutile ici).
 *
 * <p>Sans effet si les comptes fictifs existent déjà ; les départements, filières et
 * l'année déjà présents (mêmes codes) sont réutilisés.
 */
@Component
public class DonneesFictives implements ApplicationRunner {

    static final String DOMAINE = "@insta.example";
    static final int ETUDIANTS_PAR_FILIERE = 10;
    static final int ENSEIGNANTS_PAR_DEPARTEMENT = 5;

    private static final Logger LOG = LoggerFactory.getLogger(DonneesFictives.class);

    /** Code, nom, puis ses deux filières : code, nom, niveau. */
    private static final List<DepartementFictif> STRUCTURE = List.of(
            new DepartementFictif("GI", "Génie informatique", List.of(
                    new FiliereFictive("GL", "Génie logiciel", Niveau.LICENCE),
                    new FiliereFictive("RT", "Réseaux et télécommunications", Niveau.LICENCE))),
            new DepartementFictif("GC", "Génie civil", List.of(
                    new FiliereFictive("BTP", "Bâtiment et travaux publics", Niveau.LICENCE),
                    new FiliereFictive("HYD", "Hydraulique et assainissement", Niveau.MASTER))),
            new DepartementFictif("GE", "Génie électrique", List.of(
                    new FiliereFictive("ER", "Énergies renouvelables", Niveau.LICENCE),
                    new FiliereFictive("EA", "Électrotechnique et automatisme", Niveau.INGENIEUR))));

    private static final List<String> PRENOMS = List.of(
            "Abakar", "Abdel", "Achta", "Adoum", "Ahmat", "Ali", "Amina", "Brahim", "Djamila", "Fatimé",
            "Hassane", "Hawa", "Idriss", "Issa", "Kaltouma", "Khadidja", "Mahamat", "Mariam", "Moussa",
            "Moustapha", "Nour", "Oumar", "Ramadane", "Saleh", "Souleymane", "Zara", "Zenaba", "Youssouf");

    private static final List<String> NOMS = List.of(
            "Abakar", "Adam", "Ahmat", "Ali", "Annadif", "Bechir", "Brahim", "Djibrine", "Haggar", "Haroun",
            "Hassan", "Hissein", "Idriss", "Mahamat", "Moussa", "Nadjib", "Oumar", "Saleh", "Taha", "Youssouf");

    /** Encadrants externes fictifs (US-19) : entreprises inventées, domaine réservé {@code .example}. */
    private static final List<ExterneFictif> EXTERNES = List.of(
            new ExterneFictif("Adoum", "Khalil", "khalil.adoum@exemple-telecom.example", "Exemple Télécom SA",
                    "Chef de projet réseau"),
            new ExterneFictif("Hissein", "Nour", "nour.hissein@exemple-energie.example", "Exemple Énergie SARL",
                    "Ingénieure solaire"));

    /**
     * Salles fictives (US-38) : 4 salles, comme le jeu de données réaliste du cahier des charges
     * (§ 10.1). Noms, capacités et équipements inventés, sans rapport avec les salles de l'INSTA.
     */
    private static final List<SalleFictive> SALLES_FICTIVES = List.of(
            new SalleFictive("Salle A", 30, "Vidéoprojecteur, tableau blanc"),
            new SalleFictive("Salle B", 30, "Vidéoprojecteur"),
            new SalleFictive("Salle C", 40, null),
            new SalleFictive("Amphithéâtre", 120, "Vidéoprojecteur, sonorisation"));

    /**
     * Spécialités fictives (US-74), cinq par département : l'enseignant n° i reçoit la i-ème et la
     * suivante. Les premières reprennent les domaines des sujets fictifs, pour que le planning
     * (US-42) trouve des correspondances.
     */
    private static final Map<String, List<String>> SPECIALITES_FICTIVES = Map.of(
            "GI", List.of("Génie logiciel", "Réseaux", "Télécommunications", "Bases de données",
                    "Sécurité informatique"),
            "GC", List.of("Structures", "Géotechnique", "Hydraulique", "Routes", "Topographie"),
            "GE", List.of("Énergie solaire", "Électrotechnique", "Automatisme", "Électronique",
                    "Réseaux électriques"));

    /**
     * Grille d'évaluation inventée (US-49), pour une seule filière : les autres montrent l'écran d'une
     * filière sans grille. Chaque libellé porte « (fictif) » : l'INSTA n'a pas fourni de grille (H-31).
     */
    private static final String FILIERE_AVEC_GRILLE = "GL";
    private static final List<LigneGrille> GRILLE_FICTIVE = List.of(
            new LigneGrille(null, "Qualité du rapport (fictif)", 30),
            new LigneGrille(null, "Travail réalisé (fictif)", 40),
            new LigneGrille(null, "Présentation orale (fictif)", 20),
            new LigneGrille(null, "Réponses aux questions (fictif)", 10));

    private static final List<String> GRADES = List.of(
            "Professeur", "Maître de conférences", "Maître-assistant", "Maître-assistant", "Assistant");

    private final DepartementRepository departements;
    private final FiliereRepository filieres;
    private final UtilisateurRepository utilisateurs;
    private final ProfilEtudiantRepository profilsEtudiants;
    private final ProfilEnseignantRepository profilsEnseignants;
    private final ProfilExterneRepository profilsExternes;
    private final SalleRepository salles;
    private final SpecialiteRepository specialites;
    private final AnneeService annees;
    private final AnneeUniversitaireRepository anneesUniversitaires;
    private final GrilleEvaluationRepository grilles;
    private final PasswordEncoder encodeur;
    private final String motDePasse;

    public DonneesFictives(DepartementRepository departements, FiliereRepository filieres,
            UtilisateurRepository utilisateurs, ProfilEtudiantRepository profilsEtudiants,
            ProfilEnseignantRepository profilsEnseignants, ProfilExterneRepository profilsExternes,
            SalleRepository salles, SpecialiteRepository specialites, AnneeService annees,
            AnneeUniversitaireRepository anneesUniversitaires, GrilleEvaluationRepository grilles,
            PasswordEncoder encodeur,
            @Value("${app.donnees-fictives.mot-de-passe:}") String motDePasse) {
        this.departements = departements;
        this.filieres = filieres;
        this.utilisateurs = utilisateurs;
        this.profilsEtudiants = profilsEtudiants;
        this.profilsEnseignants = profilsEnseignants;
        this.profilsExternes = profilsExternes;
        this.salles = salles;
        this.specialites = specialites;
        this.annees = annees;
        this.anneesUniversitaires = anneesUniversitaires;
        this.grilles = grilles;
        this.encodeur = encodeur;
        this.motDePasse = motDePasse;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (motDePasse.isBlank()) {
            return;
        }
        if (motDePasse.length() < 10 || motDePasse.chars().noneMatch(Character::isLetter)
                || motDePasse.chars().noneMatch(Character::isDigit)) {
            LOG.warn("Données fictives non créées : DEMO_PASSWORD doit contenir au moins 10 caractères, "
                    + "dont une lettre et un chiffre.");
            return;
        }
        if (utilisateurs.existsByEmailEndingWith(DOMAINE)) {
            LOG.info("Données fictives déjà présentes : rien à faire.");
        } else {
            generer();
        }
        ajouterEncadrantsExternes();
        ajouterSalles();
        ajouterGrille();
    }

    /** Grille fictive (US-49), seulement si la filière n'en a jamais eu : une vraie n'est pas remplacée. */
    private void ajouterGrille() {
        Filiere filiere = filieres.findByCode(FILIERE_AVEC_GRILLE).orElse(null);
        if (filiere == null || filiere.getResponsable() == null || grilles.existsByFiliereId(filiere.getId())) {
            return;
        }
        anneesUniversitaires.findByActiveTrue().ifPresent(annee -> {
            grilles.save(new GrilleEvaluation(filiere, annee, filiere.getResponsable(), GRILLE_FICTIVE));
            LOG.warn("Grille d'évaluation fictive créée pour {}.", filiere.getCode());
        });
    }

    /** Salles fictives (US-38), ajoutées à part pour qu'une base créée avant US-38 les reçoive. */
    private void ajouterSalles() {
        for (SalleFictive s : SALLES_FICTIVES) {
            if (salles.findByNom(s.nom()).isEmpty()) {
                salles.save(new Salle(s.nom(), s.capacite(), s.equipement()));
                LOG.warn("Salle fictive créée : {} ({} places).", s.nom(), s.capacite());
            }
        }
    }

    /**
     * Encadrants externes fictifs (US-19), ajoutés à part : une base de démonstration créée avant
     * US-19 les reçoit aussi. Les entreprises sont inventées et les adresses en {@code .example}.
     */
    private void ajouterEncadrantsExternes() {
        String empreinte = null;
        for (ExterneFictif e : EXTERNES) {
            if (utilisateurs.existsByEmail(e.email())) {
                continue;
            }
            if (empreinte == null) {
                empreinte = encodeur.encode(motDePasse);
            }
            Utilisateur u = utilisateurs.save(new Utilisateur(e.nom(), e.prenom(), e.email(), empreinte,
                    Role.ENCADRANT_EXTERNE));
            profilsExternes.save(new ProfilExterne(u, e.entreprise(), e.fonction()));
            LOG.warn("Encadrant externe fictif créé : {} ({}).", e.email(), e.entreprise());
        }
    }

    private void generer() {
        // Une seule empreinte pour tous : le mot de passe est le même et connu de l'équipe ;
        // 75 hachages BCrypt retarderaient le démarrage de plusieurs secondes.
        String empreinte = encodeur.encode(motDePasse);
        Noms noms = new Noms();
        int enseignants = 0;
        int etudiants = 0;

        int numeroDepartement = 0;
        for (DepartementFictif d : STRUCTURE) {
            numeroDepartement++;
            Departement dep = departements.findByCode(d.code())
                    .orElseGet(() -> departements.save(new Departement(d.code(), d.nom())));

            List<Utilisateur> equipe = new ArrayList<>();
            for (int i = 0; i < ENSEIGNANTS_PAR_DEPARTEMENT; i++) {
                // Les premiers enseignants de chaque département dirigent ses filières.
                Role role = i < d.filieres().size() ? Role.RESPONSABLE : Role.ENSEIGNANT;
                Utilisateur u = compte(noms.suivant(), empreinte, role);
                // Capacité d'encadrement variée, entre 3 et 8 projets.
                int capacite = 3 + (i * 7 + numeroDepartement) % 6;
                profilsEnseignants.save(new ProfilEnseignant(u, GRADES.get(i), dep, capacite));
                List<String> pool = SPECIALITES_FICTIVES.get(d.code());
                specialites.save(new Specialite(u, pool.get(i % pool.size())));
                specialites.save(new Specialite(u, pool.get((i + 1) % pool.size())));
                equipe.add(u);
                enseignants++;
            }

            for (int f = 0; f < d.filieres().size(); f++) {
                FiliereFictive ff = d.filieres().get(f);
                Utilisateur responsable = equipe.get(f);
                Filiere filiere = filieres.findByCode(ff.code()).orElseGet(() -> filieres.save(
                        new Filiere(ff.code(), ff.nom(), ff.niveau(), dep, responsable)));
                if (filiere.getResponsable() == null) {
                    // Filière déjà présente mais sans responsable : on lui en donne un.
                    filiere.modifier(filiere.getCode(), filiere.getNom(), filiere.getNiveau(),
                            filiere.getDepartement(), responsable);
                }
                for (int n = 1; n <= ETUDIANTS_PAR_FILIERE; n++) {
                    Utilisateur u = compte(noms.suivant(), empreinte, Role.ETUDIANT);
                    profilsEtudiants.save(new ProfilEtudiant(u, "FICT-%s-%03d".formatted(ff.code(), n), filiere));
                    etudiants++;
                }
            }
        }

        if (annees.lister().isEmpty()) {
            annees.creer(new DemandeAnnee("2025-2026", LocalDate.of(2025, 10, 1), LocalDate.of(2026, 7, 31)));
        }
        LOG.warn("DONNÉES FICTIVES créées : {} départements, {} filières, {} enseignants, {} étudiants "
                + "(adresses {} , mot de passe DEMO_PASSWORD). Ne jamais activer en production.",
                STRUCTURE.size(), STRUCTURE.stream().mapToInt(d -> d.filieres().size()).sum(),
                enseignants, etudiants, DOMAINE);
    }

    private Utilisateur compte(String[] prenomNom, String empreinte, Role role) {
        String prenom = prenomNom[0];
        String nom = prenomNom[1];
        String email = sansAccents(prenom + "." + nom).toLowerCase(Locale.ROOT) + DOMAINE;
        return utilisateurs.save(new Utilisateur(nom, prenom, email, empreinte, role));
    }

    private static String sansAccents(String texte) {
        return Normalizer.normalize(texte, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    /**
     * Couples prénom-nom tous différents. Ils sont parcourus avec un pas fixe premier avec
     * leur nombre : chaque couple sort une fois, dans un ordre mélangé mais reproductible.
     */
    private static final class Noms {
        private static final int PAS = 173;

        private final List<String[]> couples = new ArrayList<>();
        private int position;

        Noms() {
            Set<String> vus = new HashSet<>();
            for (String p : PRENOMS) {
                for (String n : NOMS) {
                    if (!p.equals(n) && vus.add(p + n)) {
                        couples.add(new String[] {p, n});
                    }
                }
            }
        }

        /** Le pas est premier avec le nombre de couples (550) : aucune répétition. */
        String[] suivant() {
            return couples.get((position++ * PAS + 41) % couples.size());
        }
    }

    private record ExterneFictif(String nom, String prenom, String email, String entreprise, String fonction) {
    }

    private record SalleFictive(String nom, int capacite, String equipement) {
    }

    private record DepartementFictif(String code, String nom, List<FiliereFictive> filieres) {
    }

    private record FiliereFictive(String code, String nom, Niveau niveau) {
    }
}
