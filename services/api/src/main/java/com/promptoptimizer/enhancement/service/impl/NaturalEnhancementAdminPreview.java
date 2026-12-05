package com.promptoptimizer.enhancement.service.impl;

import com.promptoptimizer.identity.domain.MainlandPhone;
import com.promptoptimizer.identity.domain.UserIdentityKey;
import com.promptoptimizer.identity.domain.UserIdentityStatus;
import com.promptoptimizer.identity.mapper.UserIdentityMapper;
import com.promptoptimizer.identity.security.PlatformAdminAccess;
import com.promptoptimizer.identity.service.ActorIdentity;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 用配置绑定一个管理员账号。用户名或大陆手机号只用于查找身份，授权依据是已认证的账号 ID 和当前平台角色。 */
@Component
public class NaturalEnhancementAdminPreview {
    private final List<UserIdentityKey> loginKeys;
    private final UserIdentityMapper identities;
    private final PlatformAdminAccess admins;

    /** 空配置关闭试用。大陆手机号按 E.164 手机身份查找，同时兼容同名用户名；配置只在服务端读取。 */
    public NaturalEnhancementAdminPreview(
            @Value("${app.enhancement.natural.admin-preview-username:}") String username,
            ObjectProvider<UserIdentityMapper> identities,
            PlatformAdminAccess admins) {
        this.loginKeys = loginKeys(username);
        this.identities = identities.getIfAvailable();
        this.admins = admins;
    }

    /**
     * 手机号登录的身份键是 PHONE/+86，不是 11 位数字用户名。
     * 两种键都查，任一有效身份属于当前管理员即可；其他账号和已撤销身份仍回退日常版本。
     */
    public boolean appliesTo(ActorIdentity actor) {
        if (loginKeys.isEmpty() || identities == null) return false;
        for (UserIdentityKey loginKey : loginKeys) {
            var identity = identities.selectByLoginKey(loginKey.type(), loginKey.issuer(), loginKey.normalizedIdentifier());
            if (identity != null && identity.getStatus() == UserIdentityStatus.ACTIVE
                    && actor.userId().equals(identity.getUserId()) && admins.isActivePlatformAdmin(actor.userId())) {
                return true;
            }
        }
        return false;
    }

    /** 非法手机号只保留用户名键；两种格式都不合法时关闭试用，避免启动失败。 */
    private static List<UserIdentityKey> loginKeys(String configured) {
        if (configured == null || configured.isBlank()) return List.of();
        String value = configured.trim();
        var keys = new ArrayList<UserIdentityKey>();
        try {
            keys.add(UserIdentityKey.phone(MainlandPhone.normalize(value)));
        } catch (RuntimeException ignored) {
            // 配置不是大陆手机号时，只按用户名查找。
        }
        try {
            keys.add(UserIdentityKey.username(value));
        } catch (RuntimeException ignored) {
            // 纯手机号不必同时是合法用户名。
        }
        return List.copyOf(keys);
    }
}
