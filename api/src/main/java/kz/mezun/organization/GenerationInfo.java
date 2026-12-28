package kz.mezun.organization;

import java.util.UUID;

public record GenerationInfo(UUID id, int graduationYear, SchoolInfo school) {}
