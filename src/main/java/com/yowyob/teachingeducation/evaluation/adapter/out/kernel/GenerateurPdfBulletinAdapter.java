package com.yowyob.teachingeducation.evaluation.adapter.out.kernel;

import com.yowyob.teachingeducation.evaluation.application.port.out.GenerateurBulletinPdfPort;
import com.yowyob.teachingeducation.evaluation.domain.CalculateurMoyennes;
import com.yowyob.teachingeducation.evaluation.domain.StructureSemestre;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Générateur PDF 1.4 côté serveur pour les relevés et bulletins de notes (CU25), sans dépendance
 * externe. Encode le texte en WinAnsi (ISO-8859-1) avec pagination automatique A4.
 */
@Component
class GenerateurPdfBulletinAdapter implements GenerateurBulletinPdfPort {

    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'")
            .withZone(ZoneOffset.UTC);
    private static final int LARGEUR_A4 = 595;
    private static final int HAUTEUR_A4 = 842;
    private static final int MARGE_GAUCHE = 45;
    private static final int Y_DEPART = 790;
    private static final int Y_MIN = 55;

    @Override
    public byte[] genererBulletinPdf(
            UUID institutionId,
            StructureSemestre structure,
            CalculateurMoyennes.ResultatSemestre resultat,
            int versionBulletin,
            Instant genereLe) {

        List<LignePdf> lignes = construireLignes(institutionId, structure, resultat, versionBulletin, genereLe);
        List<String> streamsPages = paginer(lignes);
        return assemblerDocumentPdf(streamsPages);
    }

    private static List<LignePdf> construireLignes(
            UUID institutionId,
            StructureSemestre structure,
            CalculateurMoyennes.ResultatSemestre resultat,
            int versionBulletin,
            Instant genereLe) {

        List<LignePdf> lignes = new ArrayList<>();
        lignes.add(new LignePdf(true, 15, "TEACHING / EDUCATION - RELEVE DE NOTES ET BULLETIN"));
        lignes.add(new LignePdf(false, 10, "Institution : " + institutionId));
        lignes.add(new LignePdf(false, 10, "Etudiant : " + resultat.etudiantId()
                + "   |   Semestre : " + structure.libelle()));
        lignes.add(new LignePdf(false, 10, "Programme (version) : " + structure.programmeVersionId()
                + "   |   Version bulletin : v" + versionBulletin));
        lignes.add(new LignePdf(false, 10, "Reglement v" + resultat.reglementVersion()
                + " (seuil validation : " + resultat.seuilValidation() + "/20, sans compensation)"));
        lignes.add(new LignePdf(false, 9, "Calcul #" + resultat.calculId()
                + "   |   Emis le : " + FORMAT_DATE.format(genereLe)));
        lignes.add(new LignePdf(false, 10, "----------------------------------------------------------------------------------------------"));

        for (CalculateurMoyennes.ResultatUe ue : resultat.ues()) {
            String statutUe = ue.nonEvaluee() ? "NON EVALUEE" : (ue.validee() ? "VALIDEE" : "NON VALIDEE");
            String moyUe = ue.moyenne() == null ? "-" : ue.moyenne() + "/20";
            lignes.add(new LignePdf(true, 11, String.format("UE %s - %s | Moyenne: %s | Credits: %d/%d | %s",
                    ue.code(), ue.libelle(), moyUe, ue.creditsAcquis(), ue.credits(), statutUe)));

            for (CalculateurMoyennes.ResultatMatiere m : ue.matieres()) {
                String moyMat = m.nonEvaluee() ? "non evaluee" : m.moyenne() + "/20";
                lignes.add(new LignePdf(false, 10, String.format("   - [%s] %s (coef %s) : %s",
                        m.code(), m.libelle(), m.coefficient().stripTrailingZeros().toPlainString(), moyMat)));

                for (CalculateurMoyennes.DetailNoteEvaluation n : m.notes()) {
                    String val = n.exclue() ? "EXCLUE (" + n.statutPresence() + ")"
                            : (n.noteRetenueSur20() == null ? "-" : n.noteRetenueSur20() + "/20");
                    lignes.add(new LignePdf(false, 9, String.format("       * %s (%s, coef %s, v%d) : %s",
                            n.titre(), n.type(), n.coefficient().stripTrailingZeros().toPlainString(),
                            n.versionNote(), val)));
                }
            }
            lignes.add(new LignePdf(false, 6, ""));
        }

        lignes.add(new LignePdf(false, 10, "----------------------------------------------------------------------------------------------"));
        String moySem = resultat.nonEvalue() ? "Non evalue" : resultat.moyenneSemestre() + " / 20";
        lignes.add(new LignePdf(true, 12, "MOYENNE DU SEMESTRE : " + moySem));
        lignes.add(new LignePdf(true, 12, "CREDITS ACQUIS : "
                + resultat.creditsAcquis() + " / " + resultat.creditsTotaux()));
        lignes.add(new LignePdf(false, 9, "Document officiel genere cote serveur - toute modification produit une nouvelle version."));
        return lignes;
    }

    private static List<String> paginer(List<LignePdf> lignes) {
        List<String> pages = new ArrayList<>();
        StringBuilder stream = new StringBuilder();
        int y = Y_DEPART;

        for (LignePdf ligne : lignes) {
            int pas = ligne.taille() + 5;
            if (y - pas < Y_MIN) {
                pages.add(stream.toString());
                stream.setLength(0);
                y = Y_DEPART;
            }
            String police = ligne.gras() ? "/F2" : "/F1";
            stream.append("BT ")
                    .append(police).append(' ').append(ligne.taille()).append(" Tf ")
                    .append(MARGE_GAUCHE).append(' ').append(y).append(" Td ")
                    .append('(').append(echapperTextePdf(ligne.texte())).append(") Tj ")
                    .append("ET\n");
            y -= pas;
        }
        if (stream.length() > 0 || pages.isEmpty()) {
            pages.add(stream.toString());
        }
        return pages;
    }

    private static byte[] assemblerDocumentPdf(List<String> streamsPages) {
        int nbPages = streamsPages.size();
        // Objets : 1=Catalog, 2=Pages, 3=Helvetica, 4=Helvetica-Bold, puis (Page, Content) * nbPages
        List<String> objets = new ArrayList<>();
        objets.add("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");

        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < nbPages; i++) {
            int pageObjId = 5 + i * 2;
            if (i > 0) {
                kids.append(' ');
            }
            kids.append(pageObjId).append(" 0 R");
        }
        objets.add("2 0 obj\n<< /Type /Pages /Kids [" + kids + "] /Count " + nbPages + " >>\nendobj\n");
        objets.add("3 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>\nendobj\n");
        objets.add("4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>\nendobj\n");

        for (int i = 0; i < nbPages; i++) {
            int pageObjId = 5 + i * 2;
            int contentObjId = pageObjId + 1;
            String contenu = streamsPages.get(i);
            byte[] contenuBytes = contenu.getBytes(StandardCharsets.ISO_8859_1);
            objets.add(pageObjId + " 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 "
                    + LARGEUR_A4 + " " + HAUTEUR_A4 + "] "
                    + "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> "
                    + "/Contents " + contentObjId + " 0 R >>\nendobj\n");
            objets.add(contentObjId + " 0 obj\n<< /Length " + contenuBytes.length + " >>\nstream\n"
                    + contenu + "endstream\nendobj\n");
        }

        StringBuilder pdf = new StringBuilder("%PDF-1.4\n");
        List<Integer> offsets = new ArrayList<>();
        for (String obj : objets) {
            offsets.add(pdf.toString().getBytes(StandardCharsets.ISO_8859_1).length);
            pdf.append(obj);
        }

        int xrefOffset = pdf.toString().getBytes(StandardCharsets.ISO_8859_1).length;
        int totalObjs = objets.size() + 1;
        pdf.append("xref\n0 ").append(totalObjs).append("\n");
        pdf.append("0000000000 65535 f \n");
        for (Integer off : offsets) {
            pdf.append(String.format("%010d 00000 n \n", off));
        }
        pdf.append("trailer\n<< /Size ").append(totalObjs).append(" /Root 1 0 R >>\n");
        pdf.append("startxref\n").append(xrefOffset).append("\n%%EOF\n");
        return pdf.toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    private static String echapperTextePdf(String texte) {
        StringBuilder sb = new StringBuilder(texte.length());
        for (int i = 0; i < texte.length(); i++) {
            char c = texte.charAt(i);
            if (c == '(' || c == ')' || c == '\\') {
                sb.append('\\').append(c);
            } else if (c >= 32 && c <= 255) {
                sb.append(c);
            } else {
                sb.append(' ');
            }
        }
        return sb.toString();
    }

    private record LignePdf(boolean gras, int taille, String texte) {
    }
}
