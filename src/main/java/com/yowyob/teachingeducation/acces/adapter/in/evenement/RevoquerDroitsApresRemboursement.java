package com.yowyob.teachingeducation.acces.adapter.in.evenement;

import com.yowyob.teachingeducation.acces.application.port.in.GererAvoirUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.RegistreRevenusUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.RevoquerDroitUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.RevoquerDroitUseCase.Cible;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Séquestre remboursé avant libération (annulation ou vente contestée) : la vente n'a pas eu lieu. Le droit
 * ACHAT est révoqué, l'avoir utilisé revient à l'apprenant, et le registre annule la vente si elle y figurait.
 * Le remboursement du Kernel est toujours total ; il porte sur un séquestre, donc sur un vendeur : si la
 * commande en comptait plusieurs, {@code lignes} désigne ce qui est remboursé et les autres droits restent.
 */
@Component
class RevoquerDroitsApresRemboursement implements AbonneEvenement {

    private final RevoquerDroitUseCase droits;
    private final GererAvoirUseCase avoirs;
    private final RegistreRevenusUseCase registre;

    RevoquerDroitsApresRemboursement(RevoquerDroitUseCase droits, GererAvoirUseCase avoirs,
            RegistreRevenusUseCase registre) {
        this.droits = droits;
        this.avoirs = avoirs;
        this.registre = registre;
    }

    @Override
    public String nom() {
        return "acces.remboursement";
    }

    @Override
    public Set<String> types() {
        return Set.of("vente.paiement.rembourse");
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        Remboursement r = evenement.charge(Remboursement.class);
        String paiement = r.paiementId().toString();
        String motif = "remboursement" + (r.motif() == null ? "" : " (" + r.motif() + ")");
        Mono<Long> revocation = r.lignes() == null || r.lignes().isEmpty()
                ? droits.revoquerParReference(OrigineDroit.ACHAT, paiement, motif)
                : droits.revoquerParReferenceEtCibles(OrigineDroit.ACHAT, paiement, cibles(r.lignes()), motif);
        Mono<Void> avoir = r.avoirRestitueXaf() != null && r.avoirRestitueXaf() > 0
                ? avoirs.restituer(r.acheteurId(), paiement, r.avoirRestitueXaf())
                : Mono.empty();
        Mono<Void> vente = r.sequestreId() == null ? Mono.empty() : registre.annulerVente(r.sequestreId());
        return revocation.then(avoir).then(vente);
    }

    private static List<Cible> cibles(List<Ligne> lignes) {
        List<Cible> cibles = new ArrayList<>();
        for (Ligne l : lignes) {
            if (Boolean.TRUE.equals(l.coursComplet())) {
                cibles.add(new Cible(TypeCible.COURS, l.coursId().toString()));
            }
            if (l.uniteIds() != null) {
                l.uniteIds().forEach(u -> cibles.add(new Cible(TypeCible.UNITE, u.toString())));
            }
        }
        return cibles;
    }

    record Remboursement(UUID paiementId, String acheteurId, String sequestreId, String motif, Long avoirRestitueXaf,
            List<Ligne> lignes) {
    }

    record Ligne(UUID coursId, List<UUID> uniteIds, Boolean coursComplet) {
    }
}
