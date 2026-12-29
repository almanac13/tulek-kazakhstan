package kz.mezun.membership;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import kz.mezun.organization.GenerationInfo;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "memberships")
class Membership {

  @Id
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  private UUID userId;
  private UUID generationId;
  private String className;

  @Enumerated(EnumType.STRING)
  private MembershipStatus status;

  private String mezunId;
  private UUID reviewedBy;
  private Instant reviewedAt;
  private String rejectionReason;
  private Instant createdAt;
  private Instant submittedAt;

  protected Membership() {}

  Membership(UUID userId, UUID generationId, String className) {
    this.userId = userId;
    this.createdAt = Instant.now();
    submit(generationId, className);
  }

  /** Первая или повторная подача. Сведения о прошлом отказе остаются только в журнале. */
  final void submit(UUID generationId, String className) {
    this.generationId = generationId;
    this.className = className;
    this.status = MembershipStatus.pending;
    this.submittedAt = Instant.now();
    this.reviewedBy = null;
    this.reviewedAt = null;
    this.rejectionReason = null;
  }

  void approve(UUID reviewer, String mezunId) {
    this.status = MembershipStatus.approved;
    this.mezunId = mezunId;
    reviewed(reviewer);
  }

  void reject(UUID reviewer, String reason) {
    this.status = MembershipStatus.rejected;
    this.rejectionReason = reason;
    reviewed(reviewer);
  }

  void block() {
    this.status = MembershipStatus.blocked;
  }

  /** Возвращает состояние до блокировки: оно видно по остальным полям. */
  void unblock() {
    if (mezunId != null) {
      status = MembershipStatus.approved;
    } else {
      status = rejectionReason != null ? MembershipStatus.rejected : MembershipStatus.pending;
    }
  }

  private void reviewed(UUID reviewer) {
    this.reviewedBy = reviewer;
    this.reviewedAt = Instant.now();
  }

  MembershipInfo info(GenerationInfo generation) {
    return new MembershipInfo(id, userId, status, generation, className, mezunId, rejectionReason);
  }

  UUID id() {
    return id;
  }

  UUID userId() {
    return userId;
  }

  UUID generationId() {
    return generationId;
  }

  String className() {
    return className;
  }

  MembershipStatus status() {
    return status;
  }

  Instant submittedAt() {
    return submittedAt;
  }
}
