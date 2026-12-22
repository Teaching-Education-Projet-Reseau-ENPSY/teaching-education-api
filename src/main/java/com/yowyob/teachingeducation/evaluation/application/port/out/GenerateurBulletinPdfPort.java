package com.yowyob.teachingeducation.evaluation.application.port.out;

import com.yowyob.teachingeducation.evaluation.domain.CalculateurMoyennes;
import com.yowyob.teachingeducation.evaluation.domain.StructureSemestre;
import java.time.Instant;
import java.util.UUID;

/** Port de génération de documents PDF pour les relevés et bulletins de notes. */
public interface GenerateurBulletinPdfPort {

    byte[] genererBulletinPdf(
            UUID institutionId,
            StructureSemestre structure,
            CalculateurMoyennes.ResultatSemestre resultat,
            int versionBulletin,
            Instant genereLe);
}
