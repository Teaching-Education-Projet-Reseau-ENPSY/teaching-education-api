package com.yowyob.teachingeducation.adapter.out.kernel;

import java.time.Duration;
import java.util.concurrent.TimeoutException;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import com.yowyob.teachingeducation.adapter.in.web.KernelApiException;

@Component
public class AdministrationKernelClient {

  private static final Duration TIMEOUT = Duration.ofSeconds(10);
  private static final String BASE_PATH = "/api/administration";
  private final WebClient kernelWebClient;

  public AdministrationKernelClient(WebClient kernelWebClient) {
    this.kernelWebClient = kernelWebClient;
  }

  public Mono<String> get(String path) {
    return kernelWebClient.get()
        .uri(resolve(path))
        .retrieve()
        .bodyToMono(String.class)
        .transform(this::guard);
  }

  public Mono<String> post(String path, Object body) {
    return kernelWebClient.post()
        .uri(resolve(path))
        .bodyValue(body)
        .retrieve()
        .bodyToMono(String.class)
        .transform(this::guard);
  }

  /**
   * Borne l'appel dans le temps et traduit les échecs techniques en KernelApiException : un appel
   * Kernel bloqué ne doit pas immobiliser une requête entrante, et l'appelant n'a pas à connaître
   * WebClient.
   */
  private Mono<String> guard(Mono<String> call) {
    return call
        .timeout(TIMEOUT)
        .onErrorMap(WebClientResponseException.class,
            error -> new KernelApiException(error.getStatusCode().value(),
                "Kernel " + BASE_PATH + " a répondu " + error.getStatusCode().value(), error))
        .onErrorMap(TimeoutException.class,
            error -> new KernelApiException(504, "Kernel " + BASE_PATH + " n'a pas répondu dans les "
                + TIMEOUT.toSeconds() + "s", error));
  }

  private String resolve(String path) {
    if (path == null || path.isBlank() || "/".equals(path)) {
      return BASE_PATH;
    }
    return BASE_PATH + (path.startsWith("/") ? path : "/" + path);
  }
}
