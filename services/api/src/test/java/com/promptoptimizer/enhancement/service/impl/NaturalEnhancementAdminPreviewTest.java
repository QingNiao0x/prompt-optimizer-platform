package com.promptoptimizer.enhancement.service.impl;

import com.promptoptimizer.identity.domain.UserIdentityKey;
import com.promptoptimizer.identity.domain.UserIdentityStatus;
import com.promptoptimizer.identity.entity.UserIdentityEntity;
import com.promptoptimizer.identity.mapper.UserIdentityMapper;
import com.promptoptimizer.identity.security.PlatformAdminAccess;
import com.promptoptimizer.identity.service.ActorIdentity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** 试用选择只看服务器的身份绑定和实时管理员角色。 */
class NaturalEnhancementAdminPreviewTest {
    private final UserIdentityMapper identities = mock(UserIdentityMapper.class);
    private final PlatformAdminAccess admins = mock(PlatformAdminAccess.class);
    private final ActorIdentity primary = actor(3);
    private final ActorIdentity backup = actor(4);

    @Test
    void onlyTheConfiguredActiveAdminQualifiesAndRevocationTakesEffect() {
        var preview = preview("ADMIN");
        var key = UserIdentityKey.username("admin");
        var identity = new UserIdentityEntity();
        identity.setUserId(primary.userId());
        identity.setStatus(UserIdentityStatus.ACTIVE);
        when(identities.selectByLoginKey(key.type(), key.issuer(), key.normalizedIdentifier())).thenReturn(identity);
        when(admins.isActivePlatformAdmin(primary.userId())).thenReturn(true, false);
        when(admins.isActivePlatformAdmin(backup.userId())).thenReturn(true);

        assertThat(preview.appliesTo(primary)).isTrue();
        assertThat(preview.appliesTo(backup)).isFalse();
        verify(admins, never()).isActivePlatformAdmin(backup.userId());
        assertThat(preview.appliesTo(primary)).isFalse();
        identity.setStatus(UserIdentityStatus.REVOKED);
        assertThat(preview.appliesTo(primary)).isFalse();
        verify(admins, times(2)).isActivePlatformAdmin(primary.userId());
    }

    @Test
    void mainlandMobileMatchesThePhoneIdentityBeforeTheNumericUsername() {
        var preview = preview("15553471630");
        var phone = UserIdentityKey.phone("+8615553471630");
        var identity = new UserIdentityEntity();
        identity.setUserId(primary.userId());
        identity.setStatus(UserIdentityStatus.ACTIVE);
        when(identities.selectByLoginKey(phone.type(), phone.issuer(), phone.normalizedIdentifier())).thenReturn(identity);
        when(admins.isActivePlatformAdmin(primary.userId())).thenReturn(true);

        assertThat(preview.appliesTo(primary)).isTrue();
        verify(identities).selectByLoginKey(phone.type(), phone.issuer(), phone.normalizedIdentifier());
        verify(identities, never()).selectByLoginKey(UserIdentityKey.username("15553471630").type(),
                UserIdentityKey.username("15553471630").issuer(), "15553471630");
    }

    @Test
    void blankConfigurationAvoidsIdentityLookup() {
        assertThat(preview("").appliesTo(primary)).isFalse();
        verifyNoInteractions(identities, admins);
    }

    private NaturalEnhancementAdminPreview preview(String username) {
        var beans = new StaticListableBeanFactory();
        beans.addBean("identities", identities);
        return new NaturalEnhancementAdminPreview(username, beans.getBeanProvider(UserIdentityMapper.class), admins);
    }

    private static ActorIdentity actor(int id) {
        return new ActorIdentity(new UUID(0, id), new UUID(0, 1), new UUID(0, 2), "fixture@local", "Fixture");
    }
}
