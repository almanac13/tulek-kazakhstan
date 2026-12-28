package kz.mezun.organization;

import java.util.UUID;

public record SchoolInfo(UUID id, UUID organizationId, String name, String city, String prefix) {}
