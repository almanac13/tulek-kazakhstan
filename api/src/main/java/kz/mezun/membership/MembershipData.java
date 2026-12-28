package kz.mezun.membership;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import kz.mezun.common.PersonalData;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class MembershipData implements PersonalData {

  record Export(List<Map<String, Object>> memberships, List<RoleGrant> roles) {}

  private final Members members;
  private final AccessService access;
  private final Roles roles;
  private final JdbcClient db;

  MembershipData(Members members, AccessService access, Roles roles, JdbcClient db) {
    this.members = members;
    this.access = access;
    this.roles = roles;
    this.db = db;
  }

  @Override
  public String section() {
    return "membership";
  }

  @Override
  public Object export(UUID userId) {
    return new Export(
        members.of(List.of(userId)).stream().map(MembershipData::fields).toList(),
        access.grants(userId));
  }

  private static Map<String, Object> fields(MembershipInfo info) {
    var fields = new LinkedHashMap<String, Object>();
    fields.put("school", info.generation().school().name());
    fields.put("graduationYear", info.generation().graduationYear());
    fields.put("className", info.className());
    fields.put("status", info.status());
    fields.put("mezunId", info.mezunId());
    fields.put("rejectionReason", info.rejectionReason());
    return fields;
  }

  @Override
  public void delete(UUID userId) {
    roles.removeAll(userId);
    db.sql("delete from memberships where user_id = ?").param(userId).update();
    db.sql("delete from account_blocks where user_id = ?").param(userId).update();
  }
}
