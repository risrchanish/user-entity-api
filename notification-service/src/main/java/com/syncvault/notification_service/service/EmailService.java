package com.syncvault.notification_service.service;

import com.syncvault.notification_service.event.FileEvent;
import com.syncvault.notification_service.exception.EmailSendException;
import com.syncvault.notification_service.util.FileUtils;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

@Slf4j
@Service
public class EmailService {

    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm").withZone(ZoneOffset.UTC);

    private final JavaMailSender mailSender;
    private final String fromAddress;

    public EmailService(JavaMailSender mailSender,
                         @Value("${notification.from-address}") String fromAddress){
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
    }

    public void sendUploadNotification(String recipient, FileEvent event){
        send(recipient, "SyncVault - File Uploaded: " + event.getFileName(),
                buildBody(event, "Your file was uploaded successfully.", false));
    }

    public void sendUpdateNotification(String recipient, FileEvent event){
        send(recipient, "SyncVault - File Updated: " + event.getFileName(),
                buildBody(event, "Your file was updated to version " + event.getVersionNumber() + ".", false));
    }

    public void sendDeleteNotification(String recipient, FileEvent event){
        send(recipient, "SyncVault - File Deleted: " + event.getFileName(),
                buildBody(event, "Your file was deleted from SyncVault.", false));
    }

    public void sendConflictNotification(String recipient, FileEvent event){
        send(recipient, "SyncVault - Conflict Detected: " + event.getFileName(),
                buildBody(event, "A conflict was detected while syncing your file.", true));
    }

    private void send(String recipient, String subject, String htmlBody){
        try{
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setTo(recipient);
            helper.setFrom(fromAddress);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);
            mailSender.send(message);
        }catch(MailException | MessagingException ex){
            log.error("Failed to send email to {} subject={}", recipient, subject, ex);
            throw new EmailSendException("Failed to send email: " + subject, ex);
        }
    }

    private String buildBody(FileEvent event, String description, boolean isConflict){
        String timestamp = TIMESTAMP_FORMAT.format(event.getTimestamp()) + " UTC";
        String sizeDisplay = FileUtils.formatSize(event.getFileSize());

        StringBuilder html = new StringBuilder();
        html.append("<div style=\"font-family: Arial, sans-serif; color: #333; max-width: 600px;\">");
        html.append("<h2 style=\"color: #2d6cdf; margin-bottom: 4px;\">SyncVault</h2>");
        html.append("<p style=\"font-size: 14px; margin-top: 0;\">").append(description).append("</p>");
        html.append("<table style=\"font-size: 14px; border-collapse: collapse;\">");
        html.append(row("File name", event.getFileName()));
        html.append(row("File size", sizeDisplay));
        html.append(row("Event time", timestamp));
        html.append("</table>");

        if(isConflict){
            html.append("<p style=\"font-size: 14px; margin-top: 16px;\">");
            html.append("A conflict copy has been created. Please review and resolve the conflict in your SyncVault account.");
            html.append("</p>");
            html.append("<p style=\"font-size: 13px; color: #666;\">Conflict copy ID: ").append(event.getFileId()).append("</p>");
        }

        html.append("<p style=\"font-size: 12px; color: #999; margin-top: 24px;\">This is an automated message from SyncVault.</p>");
        html.append("</div>");
        return html.toString();
    }

    private String row(String label, String value){
        return "<tr>"
                + "<td style=\"padding: 4px 8px; font-weight: bold;\">" + label + "</td>"
                + "<td style=\"padding: 4px 8px;\">" + value + "</td>"
                + "</tr>";
    }
}