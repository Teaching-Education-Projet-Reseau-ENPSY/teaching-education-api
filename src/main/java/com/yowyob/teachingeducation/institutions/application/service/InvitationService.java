package com.yowyob.teachingeducation.institutions.application.service;

import com.yowyob.teachingeducation.institutions.InvitationProperties;
import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase;
import com.yowyob.teachingeducation.institutions.application.port.out.InvitationAccepteeCharge;
import com.yowyob.teachingeducation.institutions.application.port.out.InvitationRepositoryPort;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.domain.EtatInvitation;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.Invitation;
import com.yowyob.teachingeducation.institutions.domain.JetonInvitation;
import com.yowyob.teachingeducation.plateforme.application.port.in.EnvoyerInvitationEmailUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.EnvoyerInvitationEmailUseCase.EnvoyerInvitationEmailCommande;
import com.yowyob.teachingeducation.plateforme.domain.ResultatEnvoiInvitation;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.shared.securite.ContexteInstitution;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Invitations de formateurs, administrateurs et étudiants (CU06-CU08). */
@Service
public class InvitationService implements GererInvitationsUseCase {

    private final ContexteRequete contexte;
    private final InstitutionRepositoryPort institutions;
    private final InvitationRepositoryPort invitations;
    private final GererAutorisationsUseCase autorisations;
    private final EnvoyerInvitationEmailUseCase envoiEmail;
    private final PublicationEvenements evenements;
    private final TransactionalOperator transaction;
    private final InvitationProperties proprietes;
    private final Clock horloge;

    public InvitationService(
            ContexteRequete contexte,
            InstitutionRepositoryPort institutions,
            InvitationRepositoryPort invitations,
            GererAutorisationsUseCase autorisations,
            EnvoyerInvitationEmailUseCase envoiEmail,
            PublicationEvenements evenements,
            TransactionalOperator transaction,
            InvitationProperties proprietes,
            @Qualifier("horlogeInstitutions") Clock horloge) {
        this.contexte = contexte;
        this.institutions = institutions;
        this.invitations = invitations;
        this.autorisations = autorisations;
        this.envoiEmail = envoiEmail;
        this.evenements = evenements;
        this.transaction = transaction;
        this.proprietes = proprietes;
        this.horloge = horloge;
    }

    @Override
    public Mono<InvitationCreee> inviter(InviterCommande commande) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> verifierInstitution(ctx, commande.institutionId())
                        .then(institution(ctx.institutionId()))
                        .flatMap(institution -> creer(
                                institution,
                                ctx.utilisateurId(),
                                commande.email(),
                                commande.role(),
                                commande.programmeVersionId()))
                        );
    }

    @Override
    public Mono<InvitationConsultee> consulter(String jeton) {
        return Mono.defer(() -> {
            String empreinte = JetonInvitation.empreinte(jeton);
            return invitations.trouverParEmpreinte(empreinte)
                    .switchIfEmpty(Mono.error(new Erreurs.RessourceIntrouvable(
                            "Invitation introuvable.")))
                    .flatMap(invitation -> {
                        Instant maintenant = horloge.instant();
                        if (invitation.etat() == EtatInvitation.EN_ATTENTE && invitation.expiree(maintenant)) {
                            return invitations.expirerSiEnAttente(invitation.id(), maintenant)
                                    .thenReturn(invitation.expirer(maintenant));
                        }
                        return Mono.just(invitation);
                    })
                    .flatMap(invitation -> institution(invitation.institutionId())
                            .map(institution -> new InvitationConsultee(
                                    invitation.id(),
                                    invitation.institutionId(),
                                    institution.nom(),
                                    masquerEmail(invitation.email()),
                                    invitation.role(),
                                    invitation.etat(),
                                    invitation.expireLe(),
                                    invitation.echecEnvoiRaison() != null)));
        });
    }

    @Override
    public Mono<InvitationAcceptee> accepter(String jeton) {
        return contexte.utilisateur().flatMap(moi -> {
            if (!moi.emailVerifie()) {
                return Mono.error(new Erreurs.AccesRefuse(
                        "L'e-mail du compte Yowyob doit être vérifié."));
            }
            String empreinte = JetonInvitation.empreinte(jeton);
            return invitations.trouverParEmpreinte(empreinte)
                    .switchIfEmpty(Mono.error(new Erreurs.RessourceIntrouvable(
                            "Invitation introuvable.")))
                    .flatMap(invitation -> accepter(moi, invitation));
        });
    }

    @Override
    public Mono<InvitationEtat> renvoyer(UUID institutionId, UUID invitationId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> verifierInstitution(ctx, institutionId)
                        .then(institution(ctx.institutionId()))
                        .flatMap(institution -> invitations.trouver(invitationId)
                                .switchIfEmpty(Mono.error(new Erreurs.RessourceIntrouvable(
                                        "Invitation introuvable.")))
                                .flatMap(invitation -> {
                                    if (invitation.institutionId().equals(ctx.institutionId()) == false) {
                                        return Mono.error(new Erreurs.AccesRefuse());
                                    }
                                    if (invitation.etat() == EtatInvitation.ACCEPTEE
                                            || invitation.etat() == EtatInvitation.ANNULEE) {
                                        return Mono.error(new Erreurs.Conflit(
                                                "INVITATION_NON_RENVERSABLE",
                                                "Cette invitation ne peut pas être renvoyée."));
                                    }
                                    JetonInvitation nouveau = JetonInvitation.generer();
                                    Instant maintenant = horloge.instant();
                                    return transaction.transactional(invitations.renvoyer(
                                                    invitation.id(),
                                                    nouveau.empreinte(),
                                                    maintenant.plus(Invitation.VALIDITE),
                                                    maintenant))
                                            .flatMap(invitationMiseAJour ->
                                                    envoyer(invitationMiseAJour, institution, ctx.utilisateurId(), nouveau))
                                            .map(this::versEtat);
                                })));
    }

    @Override
    public Mono<InvitationEtat> annuler(UUID institutionId, UUID invitationId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> verifierInstitution(ctx, institutionId)
                        .then(invitations.trouver(invitationId)
                                .switchIfEmpty(Mono.error(new Erreurs.RessourceIntrouvable(
                                        "Invitation introuvable.")))
                                .flatMap(invitation -> {
                                    if (!invitation.institutionId().equals(ctx.institutionId())) {
                                        return Mono.error(new Erreurs.AccesRefuse());
                                    }

                                    return invitations.annulerSiEnAttente(invitation.id(), horloge.instant())
                                            .flatMap(annulee -> annulee
                                                    ? Mono.just(new InvitationEtat(
                                                            invitation.id(),
                                                            EtatInvitation.ANNULEE,
                                                            invitation.expireLe(),
                                                            invitation.echecEnvoiRaison() != null))
                                                    : Mono.error(new Erreurs.Conflit(
                                                            "INVITATION_NON_ANNULABLE",
                                                            "Cette invitation ne peut pas être annulée.")));
                                })));
    }

    @Override
    public Mono<PageReponse<InvitationListee>> lister(
            UUID institutionId, EtatInvitation etat, PageDemandee page) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> verifierInstitution(ctx, institutionId)
                        .then(PageReponse.de(
                                invitations.page(ctx.institutionId(), etat, page)
                                        .map(this::versListee),
                                invitations.compter(ctx.institutionId(), etat),
                                page)));
    }

    @Override
    public Mono<ImportationResultat> importerCsv(UUID institutionId, String csv) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> verifierInstitution(ctx, institutionId)
                        .then(institution(ctx.institutionId()))
                        .flatMap(institution -> {
                            List<LigneCsv> lignes = lireCsv(csv);
                            if (lignes.size() > 500) {
                                return Mono.error(new Erreurs.RequeteInvalide(
                                        "IMPORT_TROP_GRAND",
                                        "500 lignes au plus par import."));
                            }
                            return Flux.fromIterable(lignes)
                                    .concatMap(ligne -> importerLigne(
                                            institution, ctx.utilisateurId(), ligne))
                                    .collectList()
                                    .map(ImportationResultat::new);
                        }));
    }

    private Mono<InvitationAcceptee> accepter(UtilisateurCourant moi, Invitation invitation) {
        if (invitation.etat() == EtatInvitation.ACCEPTEE) {
            return Mono.just(new InvitationAcceptee(
                    invitation.id(),
                    invitation.institutionId(),
                    invitation.role(),
                    invitation.accepteeLe(),
                    false));
        }
        if (invitation.etat() == EtatInvitation.ANNULEE
                || invitation.etat() == EtatInvitation.EXPIRE) {
            return Mono.error(new Erreurs.Conflit(
                    "INVITATION_INACTIVE",
                    "Cette invitation est annulée ou expirée."));
        }
        Instant maintenant = horloge.instant();
        if (invitation.expiree(maintenant)) {
            return invitations.expirerSiEnAttente(invitation.id(), maintenant)
                    .then(Mono.error(new Erreurs.Conflit(
                            "INVITATION_EXPIRE",
                            "Cette invitation a expiré.")));
        }
        if (moi.email() == null || !moi.email().trim().toLowerCase(Locale.ROOT)
                .equals(invitation.email())) {
            return Mono.error(new Erreurs.AccesRefuse(
                    "L'e-mail vérifié du compte Yowyob doit être exactement l'e-mail invité."));
        }

        return transaction.transactional(Mono.defer(() ->
                invitations.accepterSiEnAttente(invitation.id(), moi.id(), maintenant)
                        .flatMap(acceptee -> acceptee
                                ? autorisations.attribuer(
                                        invitation.institutionId(), moi.id(), invitation.role())
                                        .then(evenements.publier(EvenementAPublier.de(
                                                "institutions.invitation.acceptee",
                                                "invitation-acceptee:" + invitation.id(),
                                                invitation.institutionId(),
                                                new InvitationAccepteeCharge(
                                                        invitation.id(),
                                                        invitation.institutionId(),
                                                        moi.id(),
                                                        invitation.role(),
                                                        invitation.programmeVersionId(),
                                                        maintenant))))
                                        .thenReturn(new InvitationAcceptee(
                                                invitation.id(),
                                                invitation.institutionId(),
                                                invitation.role(),
                                                maintenant,
                                                true))
                                : Mono.just(new InvitationAcceptee(
                                        invitation.id(),
                                        invitation.institutionId(),
                                        invitation.role(),
                                        maintenant,
                                        false)))));
    }

    private Mono<InvitationCreee> creer(
            Institution institution,
            String administrateurId,
            String email,
            RoleCampus role,
            UUID programmeVersionId) {
        String emailNormalise = normaliserEmail(email);
        validerRole(role, programmeVersionId);
        return invitations.existeParEmail(institution.id(), emailNormalise)
                .flatMap(existe -> existe
                        ? Mono.error(new Erreurs.Conflit(
                                "INVITATION_DEJA_EXISTANTE",
                                "Une invitation est déjà en attente pour cet e-mail : utilisez Renvoyer."))
                        : Mono.defer(() -> {
                            JetonInvitation jeton = JetonInvitation.generer();
                            Invitation invitation = Invitation.creer(
                                    institution.id(),
                                    emailNormalise,
                                    role,
                                    programmeVersionId,
                                    jeton.empreinte(),
                                    horloge.instant());
                            return transaction.transactional(invitations.creer(invitation))
                                    .flatMap(enregistree -> envoyer(
                                            enregistree, institution, administrateurId, jeton));
                        }))
                .map(this::versCreee);
    }

    private Mono<Invitation> envoyer(
            Invitation invitation,
            Institution institution,
            String administrateurId,
            JetonInvitation jeton) {
        EnvoyerInvitationEmailCommande commande = new EnvoyerInvitationEmailCommande(
                invitation.email(),
                invitation.institutionId(),
                administrateurId,
                "Invitation à rejoindre " + institution.nom(),
                "",
                Map.of(
                        "lienInvitation", proprietes.lien(jeton.valeur()),
                        "nomInstitution", institution.nom(),
                        "roleCible", invitation.role().name()));
        return envoiEmail.envoyerInvitationEmail(commande)
                .flatMap(resultat -> switch (resultat) {
                    case ResultatEnvoiInvitation.Succes succes ->
                            invitations.marquerEnvoiReussi(
                                            invitation.id(), succes.kernelDeliveryId(), horloge.instant())
                                    .thenReturn(invitation.envoiReussi(
                                            succes.kernelDeliveryId(), horloge.instant()));
                    case ResultatEnvoiInvitation.Echec echec ->
                            invitations.marquerEnvoiEchoue(
                                            invitation.id(), echec.raisonSure(), horloge.instant())
                                    .thenReturn(invitation.envoiEchoue(
                                            echec.raisonSure(), horloge.instant()));
                });
    }

    private Mono<LigneImportation> importerLigne(
            Institution institution, String administrateurId, LigneCsv ligne) {
        if (ligne.erreur() != null) {
            return Mono.just(new LigneImportation(ligne.numero(), null, null, ligne.erreur()));
        }
        return creer(institution, administrateurId, ligne.email(), RoleCampus.ETUDIANT, ligne.programmeVersionId())
                .map(invitation -> new LigneImportation(
                        ligne.numero(),
                        invitation.emailMasque(),
                        invitation.etat(),
                        invitation.echecEnvoi() ? "ENVOI_ECHOUE" : null))
                .onErrorResume(e -> e instanceof Erreurs.Conflit
                        || e instanceof Erreurs.RequeteInvalide
                        || e instanceof Erreurs.RegleMetier
                        || e instanceof IllegalArgumentException,
                        e -> Mono.just(new LigneImportation(
                                ligne.numero(), masquerEmail(ligne.email()), null, e.getMessage())));
    }

    private static Mono<Void> verifierInstitution(ContexteInstitution contexte, UUID institutionId) {
        if (institutionId == null || !institutionId.equals(contexte.institutionId())) {
            return Mono.error(new Erreurs.RequeteInvalide(
                    "INSTITUTION_INVALIDE",
                    "L'institution demandée ne correspond pas à la session."));
        }
        return Mono.empty();
    }

    private Mono<Institution> institution(UUID institutionId) {
        return institutions.trouver(institutionId)
                .switchIfEmpty(Mono.error(new Erreurs.RessourceIntrouvable(
                        "Institution introuvable.")));
    }

    private static void validerRole(RoleCampus role, UUID programmeVersionId) {
        if (role == null) {
            throw new Erreurs.RequeteInvalide("ROLE_OBLIGATOIRE", "Précisez le rôle campus.");
        }
        if (role == RoleCampus.ETUDIANT && programmeVersionId == null) {
            throw new Erreurs.RequeteInvalide(
                    "PROGRAMME_OBLIGATOIRE",
                    "Une invitation étudiant exige programmeVersionId.");
        }
        if (role != RoleCampus.ETUDIANT && programmeVersionId != null) {
            throw new Erreurs.RequeteInvalide(
                    "PROGRAMME_INATTENDU",
                    "programmeVersionId est réservé aux invitations étudiant.");
        }
    }

    private static String normaliserEmail(String email) {
        if (email == null || email.isBlank()
                || !email.trim().matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new Erreurs.RequeteInvalide(
                    "EMAIL_INVITATION_INVALIDE",
                    "L'e-mail invité est invalide.");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String masquerEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        String local = email.substring(0, at);
        String domaine = email.substring(at);
        if (local.length() <= 2) {
            return local.charAt(0) + "***" + domaine;
        }
        return local.charAt(0) + "***" + local.charAt(local.length() - 1) + domaine;
    }

    private InvitationCreee versCreee(Invitation invitation) {
        return new InvitationCreee(
                invitation.id(),
                invitation.institutionId(),
                masquerEmail(invitation.email()),
                invitation.role(),
                invitation.etat(),
                invitation.expireLe(),
                invitation.echecEnvoiRaison() != null);
    }

    private InvitationEtat versEtat(Invitation invitation) {
        return new InvitationEtat(
                invitation.id(),
                invitation.etat(),
                invitation.expireLe(),
                invitation.echecEnvoiRaison() != null);
    }

    private InvitationListee versListee(Invitation invitation) {
        return new InvitationListee(
                invitation.id(),
                masquerEmail(invitation.email()),
                invitation.role(),
                invitation.etat(),
                invitation.expireLe(),
                invitation.echecEnvoiRaison() != null,
                invitation.creeLe());
    }

    private static List<LigneCsv> lireCsv(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of(new LigneCsv(1, null, null, null, null, "CSV vide."));
        }
        String[] lignes = csv.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        int debut = 0;
        if (lignes.length > 0 && lignes[0].toLowerCase(Locale.ROOT)
                .startsWith("matricule,nom,prenom,email,programmeversionid")) {
            debut = 1;
        }
        List<LigneCsv> resultat = new ArrayList<>();
        for (int i = debut; i < lignes.length; i++) {
            if (lignes[i].isBlank()) {
                continue;
            }
            String[] colonnes = decouperLigneCsv(lignes[i]);
            if (colonnes == null) {
                resultat.add(new LigneCsv(i + 1, null, null, null, null,
                        "La ligne contient des guillemets invalides ou un champ entre guillemets sur plusieurs lignes."));
                continue;
            }
            if (colonnes.length != 5) {
                resultat.add(new LigneCsv(i + 1, null, null, null, null,
                        "La ligne doit contenir 5 champs."));
                continue;
            }
            String matricule = colonnes[0].trim();
            String nom = colonnes[1].trim();
            String prenom = colonnes[2].trim();
            String email = colonnes[3].trim();
            String programme = colonnes[4].trim();
            if (matricule.isBlank() || nom.isBlank() || prenom.isBlank()) {
                resultat.add(new LigneCsv(i + 1, null, null, null, null,
                        "Matricule, nom et prénom sont obligatoires."));
                continue;
            }
            try {
                resultat.add(new LigneCsv(
                        i + 1,
                        email,
                        UUID.fromString(programme),
                        null,
                        null,
                        null));
            } catch (IllegalArgumentException e) {
                resultat.add(new LigneCsv(i + 1, null, null, null, null,
                        "programmeVersionId doit être un UUID."));
            }
        }
        return resultat;
    }

    private static String[] decouperLigneCsv(String ligne) {
        List<String> champs = new ArrayList<>();
        StringBuilder champ = new StringBuilder();
        boolean guillemets = false;
        boolean apresGuillemets = false;
        for (int i = 0; i < ligne.length(); i++) {
            char c = ligne.charAt(i);
            if (guillemets) {
                if (c == '"') {
                    if (i + 1 < ligne.length() && ligne.charAt(i + 1) == '"') {
                        champ.append('"');
                        i++;
                    } else {
                        guillemets = false;
                        apresGuillemets = true;
                    }
                } else {
                    champ.append(c);
                }
            } else if (c == ',' ) {
                champs.add(champ.toString());
                champ.setLength(0);
                apresGuillemets = false;
            } else if (c == '"' && champ.length() == 0 && !apresGuillemets) {
                guillemets = true;
            } else if (c == '"' || (apresGuillemets && !Character.isWhitespace(c))) {
                return null;
            } else {
                champ.append(c);
            }
        }
        if (guillemets) {
            return null;
        }
        champs.add(champ.toString());
        return champs.toArray(String[]::new);
    }

    private record LigneCsv(
            int numero,
            String email,
            UUID programmeVersionId,
            String matricule,
            String nom,
            String erreur) {
    }
}
