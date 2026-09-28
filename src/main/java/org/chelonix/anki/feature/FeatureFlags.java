package org.chelonix.anki.feature;

import dev.openfeature.contrib.providers.flagsmith.FlagsmithProvider;
import dev.openfeature.contrib.providers.flagsmith.FlagsmithProviderOptions;
import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.FlagEvaluationDetails;
import dev.openfeature.sdk.MutableContext;
import dev.openfeature.sdk.OpenFeatureAPI;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.io.IOException;
import java.util.Optional;

@ApplicationScoped
public class FeatureFlags {

    private static final Logger LOG = Logger.getLogger(FeatureFlags.class);
    private static final String MANGAS_FLAG = "mangas_enabled";
    private static final String DOMAIN = "anki-mangas";

    @ConfigProperty(name = "anki.flagsmith.server-key")
    Optional<String> serverKey;

    private Client client;
    private boolean configured;
    private volatile boolean environmentAvailable;

    void start(@Observes StartupEvent event) {
        String token = serverKey.orElse("");
        if (token.isBlank()) {
            LOG.info("Flagsmith is unconfigured; Mangas is disabled");
            return;
        }
        configured = true;
        if (!token.startsWith("ser.")) {
            LOG.error("Flagsmith local evaluation requires a server-side SDK token");
            return;
        }

        try {
            FlagsmithProvider provider = new FlagsmithProvider(FlagsmithProviderOptions.builder()
                    .apiKey(token)
                    .localEvaluation(true)
                    .environmentRefreshIntervalSeconds(300)
                    .httpInterceptor(chain -> {
                        try {
                            okhttp3.Response response = chain.proceed(chain.request());
                            if (!response.isSuccessful()) {
                                environmentAvailable = false;
                                LOG.errorf("Flagsmith environment request failed (HTTP %d)", response.code());
                            } else {
                                environmentAvailable = true;
                            }
                            return response;
                        } catch (IOException e) {
                            environmentAvailable = false;
                            LOG.error("Flagsmith environment request failed", e);
                            throw e;
                        }
                    })
                    .build());
            OpenFeatureAPI api = OpenFeatureAPI.getInstance();
            api.setProviderAndWait(DOMAIN, provider);
            client = api.getClient(DOMAIN);
            LOG.info("Flagsmith local evaluation registered with a 300-second refresh interval");
        } catch (RuntimeException e) {
            LOG.error("Flagsmith provider initialization failed; Mangas is unavailable", e);
        }
    }

    public boolean mangasEnabled(String userId) {
        if (!configured) {
            return false;
        }
        if (client == null || !environmentAvailable) {
            throw new IllegalStateException("Flagsmith environment is unavailable");
        }

        return evaluate(client, userId);
    }

    static boolean evaluate(Client client, String userId) {
        MutableContext context = new MutableContext();
        context.setTargetingKey(userId);
        FlagEvaluationDetails<Boolean> result = client.getBooleanDetails(MANGAS_FLAG, false, context);
        if (result.getErrorCode() != null || result.getValue() == null) {
            throw new IllegalStateException("Flagsmith flag evaluation failed: " + result.getErrorCode());
        }
        return result.getValue();
    }

    @PreDestroy
    void stop() {
        if (client != null) {
            OpenFeatureAPI.getInstance().shutdown();
        }
    }
}
