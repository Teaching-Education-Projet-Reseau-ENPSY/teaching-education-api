package com.yowyob.teachingeducation.kernel;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Core NOTIFICATION — e-mail, SMS, push, temps réel. À n'utiliser que par la façade du module plateforme.
 *
 * Endpoints disponibles : API_USAGE.md. Mode d'emploi : {@link KernelServiceClient}.
 */
@Component
public class NotificationKernelClient extends KernelServiceClient {

    public NotificationKernelClient(WebClient kernelWebClient) {
        super(kernelWebClient, "/api/notifications");
    }
}
