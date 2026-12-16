package td.insta.pfe.binome;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.BinomeService.InvitationCaduque;
import td.insta.pfe.binome.BinomeService.ReponseInvitation;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * US-21 : l'étudiant invité accepte ou refuse l'invitation, et l'auteur est prévenu. Un étudiant
 * n'appartient qu'à un seul groupe : à l'acceptation, les autres invitations en attente des deux
 * étudiants deviennent caduques et les camarades concernés sont prévenus.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class ReponseInvitationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private ProfilEtudiantRepository profils;

    @Autowired
    private AnneeService anneeService;

    @Autowired
    private AnneeUniversitaireRepository annees;

    @Autowired
    private GroupeRepository groupes;

    @Autowired
    private InvitationRepository invitations;

    @Autowired
    private BinomeInterditRepository interdits;

    @Autowired
    private ApplicationEvents evenements;

    private Filiere gl;
    private Utilisateur fatime;
    private Utilisateur brahim;
    private Utilisateur zara;
    private Utilisateur yacoub;
    private Utilisateur moussa;

    @BeforeEach
    void preparer() {
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        fatime = etudiant("Haroun", "Fatimé", "GL-001");
        brahim = etudiant("Abakar", "Brahim", "GL-002");
        zara = etudiant("Mahamat", "Zara", "GL-003");
        yacoub = etudiant("Ali", "Yacoub", "GL-004");
        moussa = etudiant("Saleh", "Moussa", "GL-005");
        anneeService.creer(new DemandeAnnee("2025-2026", LocalDate.of(2025, 10, 1), LocalDate.of(2026, 7, 31)));
    }

    @Test
    void accepterFormeLeBinomeEtPrevientLAuteur() throws Exception {
        Long id = inviter(fatime, brahim);

        repondre(brahim, id, "acceptation", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complet").value(true))
                .andExpect(jsonPath("$.membres[*].prenom", contains("Fatimé", "Brahim")))
                .andExpect(jsonPath("$.invitationsRecues", empty()));
        mockMvc.perform(get("/api/binome").with(en(fatime)))
                .andExpect(jsonPath("$.complet").value(true))
                .andExpect(jsonPath("$.invitationEnvoyee", nullValue()))
                .andExpect(jsonPath("$.dernierRefus", nullValue()));
        assertThat(invitations.findById(id).orElseThrow().getStatut()).isEqualTo(StatutInvitation.ACCEPTEE);
        assertThat(evenements.stream(ReponseInvitation.class)).singleElement().satisfies(r -> {
            assertThat(r.email()).isEqualTo(fatime.getEmail());
            assertThat(r.prenomAuteur()).isEqualTo("Fatimé");
            assertThat(r.invite()).isEqualTo("Brahim Abakar");
            assertThat(r.acceptee()).isTrue();
        });
        assertThat(evenements.stream(InvitationCaduque.class)).isEmpty();
    }

    @Test
    void lesAutresInvitationsDesDeuxEtudiantsDeviennentCaduques() throws Exception {
        inviter(brahim, moussa);               // Brahim a son propre groupe, avec une invitation en attente
        Long deFatime = inviter(fatime, brahim);
        Long deZara = inviter(zara, brahim);   // Brahim a reçu deux invitations
        Long deYacoub = inviter(yacoub, fatime); // Fatimé aussi en a reçu une

        repondre(brahim, deFatime, "acceptation", null).andExpect(status().isOk());

        var annee = annees.findByActiveTrue().orElseThrow();
        assertThat(groupes.deLEtudiant(brahim.getId(), annee.getId()).orElseThrow().getMembres())
                .extracting(m -> m.getEtudiant().getPrenom()).containsExactly("Fatimé", "Brahim");
        assertThat(invitations.findById(deZara).orElseThrow().getStatut()).isEqualTo(StatutInvitation.ANNULEE);
        assertThat(invitations.findById(deYacoub).orElseThrow().getStatut()).isEqualTo(StatutInvitation.ANNULEE);
        mockMvc.perform(get("/api/binome").with(en(moussa))).andExpect(jsonPath("$.invitationsRecues", empty()));
        mockMvc.perform(get("/api/binome").with(en(zara)))
                .andExpect(jsonPath("$.invitationEnvoyee", nullValue()))
                .andExpect(jsonPath("$.complet").value(false));

        assertThat(evenements.stream(InvitationCaduque.class))
                .extracting(InvitationCaduque::email, InvitationCaduque::explication)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(moussa.getEmail(), "L'invitation de Brahim Abakar n'est "
                                + "plus valable : Brahim Abakar a formé un binôme avec Fatimé Haroun."),
                        org.assertj.core.groups.Tuple.tuple(zara.getEmail(), "Votre invitation à Brahim Abakar a été "
                                + "annulée : Brahim Abakar a formé un binôme avec Fatimé Haroun."),
                        org.assertj.core.groups.Tuple.tuple(yacoub.getEmail(), "Votre invitation à Fatimé Haroun a été "
                                + "annulée : Fatimé Haroun a formé un binôme avec Brahim Abakar."));
    }

    @Test
    void invitationsCroiseesSansEMailSuperflu() throws Exception {
        inviter(fatime, brahim);
        Long deBrahim = inviter(brahim, fatime);

        repondre(fatime, deBrahim, "acceptation", null)
                .andExpect(jsonPath("$.membres[*].prenom", contains("Brahim", "Fatimé")));
        mockMvc.perform(get("/api/binome").with(en(brahim)))
                .andExpect(jsonPath("$.complet").value(true))
                .andExpect(jsonPath("$.invitationsRecues", empty()));
        assertThat(evenements.stream(InvitationCaduque.class)).isEmpty();
        assertThat(evenements.stream(ReponseInvitation.class)).singleElement()
                .satisfies(r -> assertThat(r.email()).isEqualTo(brahim.getEmail()));
    }

    @Test
    void refuserAvecUnMotifQueLAuteurRetrouve() throws Exception {
        Long id = inviter(fatime, brahim);

        repondre(brahim, id, "refus", "{\"motif\":\"  Je travaille déjà avec Zara.  \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invitationsRecues", empty()))
                .andExpect(jsonPath("$.complet").value(false));
        assertThat(evenements.stream(ReponseInvitation.class)).singleElement().satisfies(r -> {
            assertThat(r.acceptee()).isFalse();
            assertThat(r.motif()).isEqualTo("Je travaille déjà avec Zara.");
        });
        mockMvc.perform(get("/api/binome").with(en(fatime)))
                .andExpect(jsonPath("$.invitationEnvoyee", nullValue()))
                .andExpect(jsonPath("$.dernierRefus.etudiant.prenom").value("Brahim"))
                .andExpect(jsonPath("$.dernierRefus.motif").value("Je travaille déjà avec Zara."))
                .andExpect(jsonPath("$.dernierRefus.date").exists());

        // Fatimé peut inviter quelqu'un d'autre ; le refus n'est plus affiché tant qu'elle attend.
        inviter(fatime, zara);
        mockMvc.perform(get("/api/binome").with(en(fatime))).andExpect(jsonPath("$.dernierRefus", nullValue()));
    }

    @Test
    void refuserSansMotif() throws Exception {
        Long id = inviter(fatime, brahim);
        repondre(brahim, id, "refus", null).andExpect(status().isOk());
        assertThat(invitations.findById(id).orElseThrow().getMotifRefus()).isNull();
        Long autre = inviter(fatime, zara);
        repondre(zara, autre, "refus", "{\"motif\":\"   \"}").andExpect(status().isOk());
        assertThat(invitations.findById(autre).orElseThrow().getMotifRefus()).isNull();
        assertThat(evenements.stream(ReponseInvitation.class)).allSatisfy(r -> assertThat(r.motif()).isNull());
    }

    @Test
    void seulLInviteRepondEtUneSeuleFois() throws Exception {
        Long id = inviter(fatime, brahim);
        repondre(zara, id, "acceptation", null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Cette invitation n'existe pas ou n'attend plus de réponse."));
        repondre(fatime, id, "refus", null).andExpect(status().isNotFound());
        repondre(brahim, id, "refus", "{\"motif\":\"" + "x".repeat(Invitation.MOTIF_MAX + 1) + "\"}")
                .andExpect(status().isBadRequest());
        repondre(brahim, id, "refus", null).andExpect(status().isOk());
        repondre(brahim, id, "acceptation", null).andExpect(status().isNotFound());
        repondre(brahim, 999_999L, "acceptation", null).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/binome/invitations/" + id + "/acceptation")
                .with(jwt().jwt(j -> j.subject(fatime.getId().toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_ENSEIGNANT"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void pasDAcceptationQuandLaFiliereInterditLesBinomes() throws Exception {
        Long id = inviter(fatime, brahim);
        interdits.save(new BinomeInterdit(gl, annees.findByActiveTrue().orElseThrow(), brahim));
        repondre(brahim, id, "acceptation", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Les binômes ne sont pas autorisés en filière GL pour "
                        + "l'année 2025-2026 : chaque étudiant réalise son PFE seul."));
    }

    // ---------- Outils ----------

    private Utilisateur etudiant(String nom, String prenom, String matricule) {
        Utilisateur u = utilisateurs.save(new Utilisateur(nom, prenom,
                matricule.toLowerCase() + "@insta.example", "x", Role.ETUDIANT));
        profils.save(new ProfilEtudiant(u, matricule, gl));
        return u;
    }

    /** Envoie l'invitation et rend son identifiant. */
    private Long inviter(Utilisateur auteur, Utilisateur invite) throws Exception {
        mockMvc.perform(post("/api/binome/invitation").with(en(auteur))
                .contentType(MediaType.APPLICATION_JSON).content("{\"etudiantId\":" + invite.getId() + "}"))
                .andExpect(status().isOk());
        var annee = annees.findByActiveTrue().orElseThrow();
        return invitations.recues(invite.getId(), annee.getId()).stream()
                .filter(i -> i.getGroupe().getMembres().getFirst().getEtudiant().getId().equals(auteur.getId()))
                .findFirst().orElseThrow().getId();
    }

    private ResultActions repondre(Utilisateur etudiant, Long invitationId, String reponse, String corps)
            throws Exception {
        var requete = post("/api/binome/invitations/" + invitationId + "/" + reponse).with(en(etudiant));
        if (corps != null) {
            requete = requete.contentType(MediaType.APPLICATION_JSON).content(corps);
        }
        return mockMvc.perform(requete);
    }

    private static RequestPostProcessor en(Utilisateur etudiant) {
        return jwt().jwt(j -> j.subject(etudiant.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_ETUDIANT"));
    }
}
