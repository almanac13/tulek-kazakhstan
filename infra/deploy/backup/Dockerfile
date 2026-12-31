FROM rclone/rclone:1.76.1 AS rclone

# Версия pg_dump должна совпадать с версией базы.
FROM postgres:18.7-alpine
COPY --from=rclone /usr/local/bin/rclone /usr/local/bin/rclone
COPY lib.sh /usr/local/lib/backup-lib.sh
COPY backup.sh /usr/local/bin/backup
COPY restore.sh /usr/local/bin/restore
COPY check.sh /usr/local/bin/backup-check
COPY schedule.sh /usr/local/bin/backup-schedule
RUN mkdir /backups && chown postgres:postgres /backups \
 && chmod 755 /usr/local/bin/backup /usr/local/bin/restore /usr/local/bin/backup-check /usr/local/bin/backup-schedule
USER postgres
ENTRYPOINT []
CMD ["backup-schedule"]
