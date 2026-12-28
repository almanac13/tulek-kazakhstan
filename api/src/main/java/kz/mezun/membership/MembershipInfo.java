package kz.mezun.membership;

import java.util.UUID;
import kz.mezun.organization.GenerationInfo;

public record MembershipInfo(
    UUID id,
    MembershipStatus status,
    GenerationInfo generation,
    String className,
    String mezunId,
    String rejectionReason) {}
