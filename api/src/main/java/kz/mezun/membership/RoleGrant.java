package kz.mezun.membership;

import java.util.UUID;

public record RoleGrant(Role role, ScopeType scopeType, UUID scopeId) {}
