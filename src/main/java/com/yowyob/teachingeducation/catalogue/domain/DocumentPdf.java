package com.yowyob.teachingeducation.catalogue.domain;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/**
 * PDF d'un document délivré, produit côté serveur sans bibliothèque : une page A4 paysage en
 * Helvetica (polices standard, encodage WinAnsi). Le fichier ne dépend QUE des champs figés du
 * document (aucune date de production, aucun identifiant aléatoire) : il est reproductible octet pour
 * octet, ce qui permet de recalculer l'empreinte à la vérification (RF-CRT-02).
 *
 * <p>La mise en page est versionnée ({@link DocumentCertification#gabarit()}) : un gabarit publié ne
 * change JAMAIS (DocumentPdfTest fige son empreinte). Pour une nouvelle mise en page, ajouter un
 * gabarit et augmenter {@link #GABARIT_ACTUEL} ; les documents déjà délivrés gardent le leur.
 */
public final class DocumentPdf {

    /** Route publique de vérification de l'API. Imprimée par le gabarit 1 : ne pas la modifier. */
    public static final String CHEMIN_VERIFICATION = "/api/public/certificats/";
    /** Page de vérification du site web, celle qu'on donne à une personne. Imprimée par le gabarit 2. */
    public static final String PAGE_VERIFICATION = "/verifier/";

    private static final Charset WIN_ANSI = Charset.forName("windows-1252");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)
            .withZone(ZoneOffset.UTC);
    private static final int LARGEUR_LIGNE = 85;

    private DocumentPdf() {
    }

    /** Gabarit des documents délivrés à partir de maintenant. */
    public static final int GABARIT_ACTUEL = 2;

    public static byte[] generer(DocumentCertification d) {
        return switch (d.gabarit()) {
            case 1 -> premiereMiseEnPage(d, CHEMIN_VERIFICATION + d.code());
            case 2 -> premiereMiseEnPage(d, "sur Teaching/Education, page " + PAGE_VERIFICATION + d.code());
            default -> throw new IllegalStateException("Gabarit de document inconnu : " + d.gabarit());
        };
    }

    /**
     * Mise en page des gabarits 1 et 2 (décembre 2026), qui ne diffèrent que par l'adresse de
     * vérification : l'API pour le premier, le site web pour le second. Ne pas modifier.
     */
    private static byte[] premiereMiseEnPage(DocumentCertification d, String adresse) {
        StringBuilder flux = new StringBuilder("BT\n");
        texte(flux, "F2", 30, 70, 500, d.type().libelle());
        texte(flux, "F1", 14, 70, 450, d.type() == TypeDocument.CERTIFICAT_REUSSITE ? "Décerné à" : "Délivrée à");
        texte(flux, "F2", 22, 70, 422, d.titulaireNom());
        texte(flux, "F1", 9, 70, 404, "(nom déclaré par l'institution qui délivre ; la plateforme contrôle le compte "
                + "du titulaire)");
        int y = 385;
        for (String ligne : couper("pour la formation « " + d.formationTitre() + " » (version " + d.numero() + ")")) {
            texte(flux, "F1", 14, 70, y, ligne);
            y -= 20;
        }
        if (d.type() == TypeDocument.CERTIFICAT_REUSSITE && d.moyenne() != null) {
            texte(flux, "F1", 14, 70, y - 10, "Moyenne obtenue : " + note(d.moyenne()) + " / 20 (seuil de réussite : "
                    + note(d.seuil()) + " / 20)");
            y -= 30;
        }
        texte(flux, "F1", 12, 70, y - 30, "Délivré le " + DATE.format(d.emisLe()) + " par l'institution "
                + d.institutionId());
        texte(flux, "F1", 12, 70, y - 48, "État de l'émetteur à la date d'émission : " + d.etatEmetteur().name());
        texte(flux, "F2", 14, 70, 110, "Code de vérification : " + CodeDocument.lisible(d.code()));
        texte(flux, "F1", 11, 70, 90, "Vérification publique, sans compte : " + adresse);
        texte(flux, "F1", 9, 70, 60, "L'empreinte SHA-256 de ce fichier est enregistrée par la plateforme "
                + "Teaching/Education ; toute modification du fichier la rend différente.");
        flux.append("ET\n");
        return assembler(encoder(flux.toString()));
    }

    /** Empreinte SHA-256, en hexadécimal minuscule (64 caractères). */
    public static String empreinte(byte[] contenu) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contenu));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ mise en page

    private static List<String> couper(String texte) {
        List<String> lignes = new ArrayList<>();
        StringBuilder ligne = new StringBuilder();
        for (String mot : texte.split(" ")) {
            if (ligne.length() > 0 && ligne.length() + 1 + mot.length() > LARGEUR_LIGNE) {
                lignes.add(ligne.toString());
                ligne.setLength(0);
            }
            if (ligne.length() > 0) {
                ligne.append(' ');
            }
            ligne.append(mot);
        }
        lignes.add(ligne.toString());
        return lignes.size() > 3 ? lignes.subList(0, 3) : lignes;
    }

    private static String note(BigDecimal valeur) {
        return valeur.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    private static void texte(StringBuilder flux, String police, int taille, int x, int y, String contenu) {
        flux.append('/').append(police).append(' ').append(taille).append(" Tf 1 0 0 1 ").append(x).append(' ')
                .append(y).append(" Tm (").append(echapper(contenu)).append(") Tj\n");
    }

    /** Caractères hors WinAnsi remplacés par « ? » ; parenthèses et barres obliques inverses échappées. */
    private static String echapper(String contenu) {
        CharsetEncoder encodeur = WIN_ANSI.newEncoder();
        StringBuilder sortie = new StringBuilder();
        for (char c : contenu.toCharArray()) {
            char retenu = Character.isISOControl(c) || !encodeur.canEncode(c) ? '?' : c;
            if (retenu == '(' || retenu == ')' || retenu == '\\') {
                sortie.append('\\');
            }
            sortie.append(retenu);
        }
        return sortie.toString();
    }

    private static byte[] encoder(String flux) {
        return flux.getBytes(WIN_ANSI);
    }

    private static byte[] assembler(byte[] contenu) {
        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        List<Integer> positions = new ArrayList<>();
        ecrire(pdf, "%PDF-1.4\n%âãÏÓ\n");
        String[] objets = {
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 842 595] /Contents 4 0 R "
                    + "/Resources << /Font << /F1 5 0 R /F2 6 0 R >> >> >>",
            null,
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>",
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>"
        };
        for (int i = 0; i < objets.length; i++) {
            positions.add(pdf.size());
            ecrire(pdf, (i + 1) + " 0 obj\n");
            if (objets[i] == null) {
                ecrire(pdf, "<< /Length " + contenu.length + " >>\nstream\n");
                pdf.writeBytes(contenu);
                ecrire(pdf, "endstream");
            } else {
                ecrire(pdf, objets[i]);
            }
            ecrire(pdf, "\nendobj\n");
        }
        int xref = pdf.size();
        StringBuilder table = new StringBuilder("xref\n0 " + (objets.length + 1) + "\n0000000000 65535 f \n");
        for (int position : positions) {
            table.append(String.format(Locale.ROOT, "%010d 00000 n \n", position));
        }
        table.append("trailer\n<< /Size ").append(objets.length + 1).append(" /Root 1 0 R >>\nstartxref\n")
                .append(xref).append("\n%%EOF\n");
        ecrire(pdf, table.toString());
        return pdf.toByteArray();
    }

    private static void ecrire(ByteArrayOutputStream pdf, String texte) {
        pdf.writeBytes(texte.getBytes(StandardCharsets.ISO_8859_1));
    }
}
