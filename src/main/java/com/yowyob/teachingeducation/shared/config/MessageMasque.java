package com.yowyob.teachingeducation.shared.config;

import ch.qos.logback.classic.pattern.MessageConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import java.util.regex.Pattern;

/**
 * Message de journal sans la signature des liens de téléchargement (« signature=… »), qui vaut
 * autorisation. Spring écrit l'adresse complète, paramètres compris, dans ses journaux (DEBUG, et
 * « 500 Server Error for HTTP GET … ») : ce convertisseur remplace %m dans logback-spring.xml.
 */
public class MessageMasque extends MessageConverter {

    private static final Pattern SIGNATURE = Pattern.compile("(?i)(signature=)[^&\\s\"'<>]+");

    @Override
    public String convert(ILoggingEvent evenement) {
        return masquer(super.convert(evenement));
    }

    public static String masquer(String message) {
        return message == null || message.isEmpty() ? message : SIGNATURE.matcher(message).replaceAll("$1***");
    }
}
