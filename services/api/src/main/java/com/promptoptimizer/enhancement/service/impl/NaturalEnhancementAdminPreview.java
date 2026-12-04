package com.promptoptimizer.enhancement.service.impl;

import com.promptoptimizer.identity.domain.UserIdentityKey;
import com.promptoptimizer.identity.domain.UserIdentityStatus;
import com.promptoptimizer.identity.mapper.UserIdentityMapper;
import com.promptoptimizer.identity.security.PlatformAdminAccess;
import com.promptoptimizer.identity.service.ActorIdentity;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 用配置绑定一个管理员账号。用户名只用于查找身份，授权依据是已认证的账号 ID 和当前平台角色。 */
@Component
public class NaturalEnhancementAdminPreview {
    private final UserIdentityKey loginKey;
    private final UserIdentityMapper identities;
    private final PlatformAdminAccess admins;

    /** 空配置关闭试用。使用已有的用户名归一化规则，配置只在服务端读取。 */
    public NaturalEnhancementAdminPreview(
            @Value("${app.enhancement.natural.admin-preview-username:}") String username,
            ObjectProvider<UserIdentityMapper> identities,
            PlatformAdminAccess admins) {
        this.loginKey = username.isBlank() ? null : UserIdentityKey.username(username);
        this.identities = identities.getIfAvailable();
        this.admins = admins;
    }

    /** 无绑定、身份撤销、其他账号及已失去平台管理员角色均沿用日常增强版本。 */
    public boolean appliesTo(ActorIdentity actor) {
        if (loginKey == null || identities == null) return false;
        var identity = identities.selectByLoginKey(loginKey.type(), loginKey.issuer(), loginKey.normalizedIdentifier());
        return identity != null && identity.getStatus() == UserIdentityStatus.ACTIVE
                && actor.userId().equals(identity.getUserId()) && admins.isActivePlatformAdmin(actor.userId());
    }
}
