package com.promptoptimizer.enhancement.service.impl;

import com.promptoptimizer.identity.security.PlatformAdminAccess;
import com.promptoptimizer.identity.service.ActorIdentity;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 试用只看当前账户是否仍为启用中的平台管理员，不绑定某个手机号或用户名。 */
class NaturalEnhancementAdminPreviewTest {
    private final PlatformAdminAccess admins = mock(PlatformAdminAccess.class);
    private final NaturalEnhancementAdminPreview preview = new NaturalEnhancementAdminPreview(admins);
    private final ActorIdentity primary = actor(3);
    private final ActorIdentity other = actor(4);

    @Test
    void everyActivePlatformAdminQualifiesAndRevocationTakesEffect() {
        when(admins.isActivePlatformAdmin(primary.userId())).thenReturn(true, false);
        when(admins.isActivePlatformAdmin(other.userId())).thenReturn(true);

        assertThat(preview.appliesTo(primary)).isTrue();
        assertThat(preview.appliesTo(other)).isTrue();
        assertThat(preview.appliesTo(primary)).isFalse();
    }

    @Test
    void ordinaryAndMissingAccountsStayOnTheDailyStrategy() {
        when(admins.isActivePlatformAdmin(primary.userId())).thenReturn(false);
        assertThat(preview.appliesTo(primary)).isFalse();
        assertThat(preview.appliesTo(null)).isFalse();
    }

    private static ActorIdentity actor(int id) {
        return new ActorIdentity(new UUID(0, id), new UUID(0, 1), new UUID(0, 2), "fixture@local", "Fixture");
    }
}
