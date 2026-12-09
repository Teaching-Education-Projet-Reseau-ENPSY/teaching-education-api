package com.yowyob.teachingeducation.evaluation.application.service;

import com.yowyob.teachingeducation.evaluation.application.port.in.ConsulterResultatsPubliesUseCase;
import com.yowyob.teachingeducation.evaluation.application.port.in.GererResultatsBulletinsUseCase;
import com.yowyob.teachingeducation.evaluation.application.port.out.EvaluationNoteRepositoryPort;
import com.yowyob.teachingeducation.evaluation.application.port.out.FichierEvaluationPort;
import com.yowyob.teachingeducation.evaluation.application.port.out.GenerateurBulletinPdfPort;
import com.yowyob.teachingeducation.evaluation.application.port.out.ReglementNotesRepositoryPort;
import com.yowyob.teachingeducation.evaluation.application.port.out.ResultatBulletinRepositoryPort;
import com.yowyob.teachingeducation.evaluation.application.port.out.StructureAcademiquePort;
import com.yowyob.teachingeducation.evaluation.domain.Bulletin;
import com.yowyob.teachingeducation.evaluation.domain.CalculateurMoyennes;
import com.yowyob.teachingeducation.evaluation.domain.Evaluation;
import com.yowyob.teachingeducation.evaluation.domain.Note;
import com.yowyob.teachingeducation.evaluation.domain.ReglementNotes;
import com.yowyob.teachingeducation.evaluation.domain.StructureSemestre;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteInstitution;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

@Service
public class ResultatBulletinService implements GererResultatsBulletinsUseCase, ConsulterResultatsPubliesUseCase {

    private final ContexteRequete contexte;
    private final StructureAcademiquePort structurePort;
    private final ReglementNotesRepositoryPort reglements;
    private final EvaluationNoteRepositoryPort evaluationsNotes;
    private final ResultatBulletinRepositoryPort resultatsBulletins;
    private final GenerateurBulletinPdfPort generateurPdf;
    private final FichierEvaluationPort fichierPort;

    public ResultatBulletinService(
            ContexteRequete contexte,
            StructureAcademiquePort structurePort,
            ReglementNotesRepositoryPort reglements,
            EvaluationNoteRepositoryPort evaluationsNotes,
            ResultatBulletinRepositoryPort resultatsBulletins,
            GenerateurBulletinPdfPort generateurPdf,
            FichierEvaluationPort fichierPort) {
        this.contexte = contexte;
        this.structurePort = structurePort;
        this.reglements = reglements;
        this.evaluationsNotes = evaluationsNotes;
        this.resultatsBulletins = resultatsBulletins;
        this.generateurPdf = generateurPdf;
        this.fichierPort = fichierPort;
    }

    @Override
    public Mono<CalculateurMoyennes.ResultatSemestre> consulterMesResultats(UUID programmeVersionId, UUID semestreId) {
        return contexte.institution()
                .flatMap(ctx -> calculerEtSauvegarder(
                        ctx.institutionId(), ctx.utilisateurId(), programmeVersionId, semestreId));
    }

    @Override
    public Mono<CalculateurMoyennes.ResultatSemestre> consulterResultatsEtudiant(
            String etudiantId, UUID programmeVersionId, UUID semestreId) {
        return contexte.institution()
                .flatMap(ctx -> {
                    if (!estFormateurOuAdmin(ctx) && !ctx.utilisateurId().equals(etudiantId)) {
                        return Mono.error(new Erreurs.AccesRefuse());
                    }
                    return calculerEtSauvegarder(ctx.institutionId(), etudiantId, programmeVersionId, semestreId);
                });
    }

    @Override
    @Transactional
    public Mono<CalculateurMoyennes.ResultatSemestre> recalculer(
            String etudiantId, UUID programmeVersionId, UUID semestreId) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> calculerEtSauvegarder(
                        ctx.institutionId(), etudiantId, programmeVersionId, semestreId));
    }

    @Override
    @Transactional
    public Mono<Bulletin> genererBulletin(GenererBulletinCommande commande) {
        return contexte.institution()
                .flatMap(ctx -> {
                    String cibleEtudiant = (commande.etudiantId() == null || commande.etudiantId().isBlank())
                            ? ctx.utilisateurId() : commande.etudiantId().trim();
                    if (!estFormateurOuAdmin(ctx) && !ctx.utilisateurId().equals(cibleEtudiant)) {
                        return Mono.error(new Erreurs.AccesRefuse());
                    }
                    return chargerStructureOu404(ctx.institutionId(), commande.programmeVersionId(), commande.semestreId())
                            .flatMap(structure -> {
                                if (!structure.cloture()) {
                                    return Mono.error(new Erreurs.RegleMetier("SEMESTRE_NON_CLOTURE",
                                            "Le bulletin n'est pas disponible tant que le semestre n'est pas clôturé."));
                                }
                                return calculerEtSauvegarder(ctx.institutionId(), cibleEtudiant,
                                        commande.programmeVersionId(), commande.semestreId())
                                        .flatMap(resultat -> produireOuReutiliserBulletin(
                                                ctx.institutionId(), cibleEtudiant, structure, resultat, ctx.utilisateurId()));
                            });
                });
    }

    @Override
    public Mono<PageReponse<Bulletin>> listerBulletins(String etudiantId, PageDemandee page) {
        return contexte.institution()
                .flatMap(ctx -> {
                    String filtre = estFormateurOuAdmin(ctx) ? etudiantId : ctx.utilisateurId();
                    return PageReponse.de(
                            resultatsBulletins.listerBulletins(ctx.institutionId(), filtre, page),
                            resultatsBulletins.compterBulletins(ctx.institutionId(), filtre),
                            page);
                });
    }

    @Override
    public Mono<Bulletin> telechargerBulletinPdf(UUID bulletinId) {
        return contexte.institution()
                .flatMap(ctx -> resultatsBulletins.trouverBulletin(bulletinId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Bulletin introuvable.")))
                        .flatMap(bulletin -> {
                            if (!estFormateurOuAdmin(ctx) && !bulletin.etudiantId().equals(ctx.utilisateurId())) {
                                return Mono.error(new Erreurs.AccesRefuse());
                            }
                            return Mono.just(bulletin);
                        }));
    }

    @Override
    public Mono<ResultatCertification> consulterPourCertification(
            UUID institutionId, String etudiantId, UUID programmeVersionId, UUID semestreId) {
        return calculerEtSauvegarder(institutionId, etudiantId, programmeVersionId, semestreId)
                .map(res -> {
                    boolean toutesUesValidees = !res.ues().isEmpty()
                            && res.ues().stream().allMatch(u -> !u.nonEvaluee() && u.validee());
                    return new ResultatCertification(
                            etudiantId,
                            programmeVersionId,
                            semestreId,
                            res.moyenneSemestre(),
                            res.nonEvalue(),
                            res.creditsAcquis(),
                            res.creditsTotaux(),
                            toutesUesValidees,
                            res);
                });
    }

    Mono<Void> recalculerSilencieuxSiStructureExiste(
            UUID institutionId, String etudiantId, UUID programmeVersionId, UUID semestreId) {
        return structurePort.trouverSemestre(programmeVersionId, semestreId, institutionId)
                .flatMap(structure -> calculerAvecStructure(institutionId, etudiantId, structure)
                        .flatMap(resultatsBulletins::enregistrerResultat))
                .then();
    }

    private Mono<CalculateurMoyennes.ResultatSemestre> calculerEtSauvegarder(
            UUID institutionId, String etudiantId, UUID programmeVersionId, UUID semestreId) {
        return chargerStructureOu404(institutionId, programmeVersionId, semestreId)
                .flatMap(structure -> calculerAvecStructure(institutionId, etudiantId, structure)
                        .flatMap(resultatsBulletins::enregistrerResultat));
    }

    private Mono<CalculateurMoyennes.ResultatSemestre> calculerAvecStructure(
            UUID institutionId, String etudiantId, StructureSemestre structure) {
        return reglements.trouverDernier(structure.programmeVersionId(), institutionId)
                .defaultIfEmpty(ReglementNotes.parDefaut(institutionId, structure.programmeVersionId()))
                .flatMap(reglement -> evaluationsNotes
                        .listerEvaluationsSemestre(institutionId, structure.programmeVersionId(), structure.semestreId())
                        .collectList()
                        .flatMap(evals -> {
                            List<UUID> evalIds = evals.stream().map(Evaluation::id).toList();
                            Mono<List<Note>> notesMono = evalIds.isEmpty()
                                    ? Mono.just(List.of())
                                    : evaluationsNotes.listerNotesEtudiantPourEvaluations(institutionId, etudiantId, evalIds)
                                            .collectList();
                            return notesMono.map(notes -> CalculateurMoyennes.calculer(
                                    UUID.randomUUID(),
                                    institutionId,
                                    etudiantId,
                                    structure,
                                    reglement,
                                    evals,
                                    notes,
                                    Instant.now()));
                        }));
    }

    private Mono<Bulletin> produireOuReutiliserBulletin(
            UUID institutionId,
            String etudiantId,
            StructureSemestre structure,
            CalculateurMoyennes.ResultatSemestre resultat,
            String acteurId) {
        return resultatsBulletins.trouverBulletinActif(institutionId, etudiantId, structure.semestreId())
                .flatMap(actif -> verifierSiCalculIdentique(institutionId, actif.calculId(), resultat)
                        .flatMap(identique -> {
                            if (identique) {
                                return Mono.just(actif);
                            }
                            return emettreNouvelleVersion(
                                    institutionId, etudiantId, structure, resultat, actif, acteurId);
                        }))
                .switchIfEmpty(Mono.defer(() -> emettreNouvelleVersion(
                        institutionId, etudiantId, structure, resultat, null, acteurId)));
    }

    private Mono<Boolean> verifierSiCalculIdentique(
            UUID institutionId, UUID ancienCalculId, CalculateurMoyennes.ResultatSemestre nouveau) {
        if (ancienCalculId == null) {
            return Mono.just(false);
        }
        String signatureNouvelle = signatureCalcul(nouveau);
        return resultatsBulletins.trouverResultat(ancienCalculId, institutionId)
                .map(ancien -> signatureNouvelle.equals(signatureCalcul(ancien)))
                .defaultIfEmpty(false);
    }

    private Mono<Bulletin> emettreNouvelleVersion(
            UUID institutionId,
            String etudiantId,
            StructureSemestre structure,
            CalculateurMoyennes.ResultatSemestre resultat,
            Bulletin precedent,
            String acteurId) {
        int version = precedent == null ? 1 : precedent.version() + 1;
        Instant maintenant = Instant.now();
        byte[] pdf = generateurPdf.genererBulletinPdf(institutionId, structure, resultat, version, maintenant);
        String empreinte = sha256Hex(pdf);

        UUID bulletinId = UUID.randomUUID();
        String nomFichier = "bulletin-" + etudiantId + "-s" + structure.semestreId() + "-v" + version + ".pdf";
        return fichierPort.enregistrerBulletinPdf(institutionId, bulletinId, nomFichier, pdf)
                .map(fichierId -> new Bulletin(
                        bulletinId, institutionId, etudiantId, structure.programmeVersionId(),
                        structure.semestreId(), version, Bulletin.StatutBulletin.ACTIF, null,
                        resultat.calculId(), fichierId, empreinte, pdf, acteurId, maintenant))
                .flatMap(nouveau -> {
                    Mono<Void> majPrecedent = precedent == null ? Mono.empty()
                            : resultatsBulletins.mettreAJourBulletin(precedent.marquerRemplace(nouveau.id())).then();
                    return majPrecedent.then(resultatsBulletins.creerBulletin(nouveau));
                });
    }

    private static String signatureCalcul(CalculateurMoyennes.ResultatSemestre r) {
        StringBuilder sb = new StringBuilder();
        sb.append(r.reglementVersion()).append('|').append(r.moyenneSemestre()).append('|').append(r.creditsAcquis());
        for (CalculateurMoyennes.ResultatUe ue : r.ues()) {
            sb.append(';').append(ue.ueId()).append(':').append(ue.moyenne()).append(':').append(ue.creditsAcquis());
            for (CalculateurMoyennes.ResultatMatiere m : ue.matieres()) {
                sb.append(',').append(m.matiereId()).append(':').append(m.moyenne());
                for (CalculateurMoyennes.DetailNoteEvaluation n : m.notes()) {
                    sb.append('#').append(n.evaluationId()).append('@').append(n.versionNote())
                            .append('/').append(n.rattrapageVersionNote());
                }
            }
        }
        return sb.toString();
    }

    private Mono<StructureSemestre> chargerStructureOu404(UUID institutionId, UUID programmeVersionId, UUID semestreId) {
        return structurePort.trouverSemestre(programmeVersionId, semestreId, institutionId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Structure de semestre introuvable.")));
    }

    private static String sha256Hex(byte[] contenu) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(contenu));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algorithme SHA-256 indisponible.", e);
        }
    }

    private static boolean estFormateurOuAdmin(ContexteInstitution ctx) {
        return ctx.aUnDe(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR);
    }
}
