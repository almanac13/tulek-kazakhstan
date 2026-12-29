package kz.mezun.moderation;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import kz.mezun.common.PageResponse;
import kz.mezun.common.Text;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class ReportController {

  record CreateReportRequest(
      @NotNull Reports.TargetType targetType,
      @NotNull UUID targetId,
      @NotNull Reports.Reason reason,
      @Schema(nullable = true) @Size(max = 500) String comment) {}

  /** {@code accepted}: нарушение было. */
  record ResolveReportRequest(@NotNull Boolean accepted) {}

  private final Reports reports;

  ReportController(Reports reports) {
    this.reports = reports;
  }

  @PostMapping("/reports")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void create(@Valid @RequestBody CreateReportRequest body) {
    reports.create(body.targetType(), body.targetId(), body.reason(), Text.clean(body.comment()));
  }

  @GetMapping("/admin/reports")
  PageResponse<Reports.ReportView> list(
      @RequestParam(defaultValue = "true") boolean open,
      @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    return reports.list(open, page, size);
  }

  @PostMapping("/admin/reports/{id}/resolve")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void resolve(@PathVariable UUID id, @Valid @RequestBody ResolveReportRequest body) {
    reports.resolve(id, body.accepted());
  }
}
