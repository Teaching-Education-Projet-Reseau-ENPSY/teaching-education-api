package com.yowyob.teachingeducation.kernel;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Core FILE — fichiers et liens signés. À n'utiliser que par la façade du module plateforme.
 *
 * Endpoints disponibles : API_USAGE.md. Mode d'emploi : {@link KernelServiceClient}.
 */
@Component
public class FileKernelClient extends KernelServiceClient {

    public FileKernelClient(WebClient kernelWebClient) {
        super(kernelWebClient, "/api/files");
    }
}
