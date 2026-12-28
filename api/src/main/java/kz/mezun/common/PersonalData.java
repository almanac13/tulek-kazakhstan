package kz.mezun.common;

import java.util.UUID;

/**
 * Личные данные, которые хранит модуль. Каждый модуль с такими данными реализует этот интерфейс,
 * тогда они попадают в выгрузку и удаляются вместе с аккаунтом.
 */
public interface PersonalData {

  /** Имя раздела в выгрузке. */
  String section();

  Object export(UUID userId);

  /** Вызывается в транзакции удаления аккаунта. */
  void delete(UUID userId);
}
