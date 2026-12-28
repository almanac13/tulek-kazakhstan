package kz.mezun.auth;

import kz.mezun.common.MezunProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.MessageSource;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Письма аккаунта. Уходят после фиксации транзакции в другом потоке, поэтому время ответа не
 * выдаёт, есть ли такой email. Секрет стоит после # в ссылке и не попадает в логи серверов.
 */
@Component
class AccountMail {

  private static final Logger log = LoggerFactory.getLogger(AccountMail.class);

  record Outgoing(String to, String subject, String text) {

    @Override
    public String toString() {
      return "Outgoing";
    }
  }

  private final ApplicationEventPublisher events;
  private final MessageSource messages;
  private final MezunProperties properties;
  private final JavaMailSender sender;

  AccountMail(
      ApplicationEventPublisher events,
      MessageSource messages,
      MezunProperties properties,
      JavaMailSender sender) {
    this.events = events;
    this.messages = messages;
    this.properties = properties;
    this.sender = sender;
  }

  void verifyEmail(String to, MailLocale locale, String token) {
    publish(to, locale, "verify", "/verify-email#token=" + token);
  }

  void alreadyRegistered(String to, MailLocale locale) {
    publish(to, locale, "exists", "/login");
  }

  void resetPassword(String to, MailLocale locale, String token) {
    publish(to, locale, "reset", "/reset-password#token=" + token);
  }

  void invitation(String to, MailLocale locale, String token) {
    publish(to, locale, "invite", "/accept-invitation#token=" + token);
  }

  private void publish(String to, MailLocale locale, String key, String path) {
    String link = properties.webBaseUrl() + "/" + locale.name() + path;
    events.publishEvent(
        new Outgoing(
            to,
            messages.getMessage(key + ".subject", null, locale.toLocale()),
            messages.getMessage(key + ".body", new Object[] {link}, locale.toLocale())));
  }

  @Async
  @TransactionalEventListener
  void send(Outgoing mail) {
    var message = new SimpleMailMessage();
    message.setFrom(properties.mailFrom());
    message.setTo(mail.to());
    message.setSubject(mail.subject());
    message.setText(mail.text());
    try {
      sender.send(message);
    } catch (MailException e) {
      // Текст исключения может содержать адрес получателя.
      log.error("Could not send mail: {}", e.getClass().getSimpleName());
    }
  }
}
