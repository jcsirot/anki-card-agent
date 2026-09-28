package org.chelonix.anki.feature;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.ErrorCode;
import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.FlagEvaluationDetails;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FeatureFlagsTest {

    @Test
    void evaluatesForEachOpaqueUser() {
        Client client = mock(Client.class);
        when(client.getBooleanDetails(eq("mangas_enabled"), eq(false), any(EvaluationContext.class)))
                .thenAnswer(invocation -> {
                    EvaluationContext context = invocation.getArgument(2);
                    return FlagEvaluationDetails.<Boolean>builder()
                            .value(context.getTargetingKey().equals("opaque-alice"))
                            .build();
                });

        assertTrue(FeatureFlags.evaluate(client, "opaque-alice"));
        assertFalse(FeatureFlags.evaluate(client, "opaque-bob"));
        ArgumentCaptor<EvaluationContext> context = ArgumentCaptor.forClass(EvaluationContext.class);
        verify(client, org.mockito.Mockito.times(2))
                .getBooleanDetails(eq("mangas_enabled"), eq(false), context.capture());
        assertEquals("opaque-alice", context.getAllValues().get(0).getTargetingKey());
        assertEquals("opaque-bob", context.getAllValues().get(1).getTargetingKey());
    }

    @Test
    void rejectsEvaluationErrorsInsteadOfTreatingDefaultAsDisabled() {
        Client client = mock(Client.class);
        when(client.getBooleanDetails(eq("mangas_enabled"), eq(false), any(EvaluationContext.class)))
                .thenReturn(FlagEvaluationDetails.<Boolean>builder()
                        .value(false).errorCode(ErrorCode.GENERAL).build());

        assertThrows(IllegalStateException.class, () -> FeatureFlags.evaluate(client, "opaque-alice"));
    }
}
