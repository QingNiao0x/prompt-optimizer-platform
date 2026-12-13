package com.promptoptimizer.enhancement.service.impl;

import com.promptoptimizer.identity.security.PlatformAdminAccess;
import com.promptoptimizer.identity.service.ActorIdentity;
import org.springframework.stereotype.Component;

/**
 * 所有仍启用的平台管理员试用当前最新自然增强。
 * 角色来自 user_account.platform_role，经 PlatformAdminAccess 读取最新账户状态；工作区角色不算平台管理员。
 */
@Component
public class NaturalEnhancementAdminPreview {
    private final PlatformAdminAccess admins;

    public NaturalEnhancementAdminPreview(PlatformAdminAccess admins) {
        this.admins = admins;
    }

    /** 账户不是 ACTIVE 或角色不再是 PLATFORM_ADMIN 时立即回到日常版本。 */
    public boolean appliesTo(ActorIdentity actor) {
        return actor != null && admins.isActivePlatformAdmin(actor.userId());
    }
}
