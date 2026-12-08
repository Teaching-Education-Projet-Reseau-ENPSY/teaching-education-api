package com.yowyob.teachingeducation.exemple.application.service;

import com.yowyob.teachingeducation.exemple.application.port.in.GererMemosUseCase;
import com.yowyob.teachingeducation.exemple.application.port.out.MemoRepositoryPort;
import com.yowyob.teachingeducation.exemple.domain.Memo;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Chaque cas d'utilisation commence par {@code contexte.institution(...)} : il obtient
 * l'institution VÉRIFIÉE et les rôles de l'utilisateur, ou échoue (401, 400, 403).
 */
@Service
public class MemoService implements GererMemosUseCase {

    private final ContexteRequete contexte;
    private final MemoRepositoryPort memos;

    public MemoService(ContexteRequete contexte, MemoRepositoryPort memos) {
        this.contexte = contexte;
        this.memos = memos;
    }

    @Override
    public Mono<Memo> creer(CreerMemoCommande commande) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .map(ctx -> Memo.nouveau(ctx.institutionId(), commande.titre(), commande.contenu(), ctx.utilisateurId()))
                .flatMap(memos::enregistrer);
    }

    @Override
    public Mono<PageReponse<Memo>> lister(PageDemandee page) {
        return contexte.institution()
                .flatMap(ctx -> PageReponse.de(memos.page(ctx.institutionId(), page), memos.compter(ctx.institutionId()), page));
    }

    @Override
    public Mono<Memo> consulter(UUID memoId) {
        return contexte.institution()
                .flatMap(ctx -> memos.trouver(memoId, ctx.institutionId()))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Mémo introuvable.")));
    }

    @Override
    public Mono<Void> supprimer(UUID memoId) {
        return contexte.institution().flatMap(ctx -> memos.trouver(memoId, ctx.institutionId())
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Mémo introuvable.")))
                .flatMap(memo -> memo.estDe(ctx.utilisateurId()) || ctx.a(RoleCampus.ADMINISTRATEUR)
                        ? memos.supprimer(memoId, ctx.institutionId())
                        : Mono.error(new Erreurs.AccesRefuse("Seul l'auteur ou un administrateur peut supprimer ce mémo."))));
    }
}
