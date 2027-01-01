package com.syncvault.notification_service.event;

import com.syncvault.notification_service.client.UserServiceClient;
import com.syncvault.notification_service.entity.ProcessedEvent;
import com.syncvault.notification_service.exception.UserServiceException;
import com.syncvault.notification_service.repository.ProcessedEventRepository;
import com.syncvault.notification_service.service.EmailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class FileEventConsumer {

    private final ProcessedEventRepository processedEventRepository;
    private final UserServiceClient userServiceClient;
    private final EmailService emailService;

    @Value("${notification.dev-recipient:}")
    private String devRecipient;

    public FileEventConsumer(ProcessedEventRepository processedEventRepository,
                             UserServiceClient userServiceClient,
                             EmailService emailService){
        this.processedEventRepository = processedEventRepository;
        this.userServiceClient = userServiceClient;
        this.emailService = emailService;
    }

    @KafkaListener(
            topics = {"file.uploaded", "file.updated", "file.deleted", "file.conflict"},
            groupId = "${spring.kafka.consumer.group-id}"
    )
    public void handleFileEvent(FileEvent event){
        if(event == null){
            log.warn("Received null FileEvent -- skipping");
            return;
        }

        if(processedEventRepository.existsById(event.getEventId())){
            log.info("Already processed event {}, skipping", event.getEventId());
            return;
        }

        String recipient;
        try{
            recipient = resolveRecipient(event.getUserId().toString());
        }catch(UserServiceException ex){
            log.error("Could not resolve recipient for userId={} eventId={} -- leaving unprocessed for Kafka retry",
                    event.getUserId(), event.getEventId(), ex);
            return;
        }

        try{
            switch(event.getEventType()){
                case "FILE_UPLOADED" -> emailService.sendUploadNotification(recipient, event);
                case "FILE_UPDATED" -> emailService.sendUpdateNotification(recipient, event);
                case "FILE_DELETED" -> emailService.sendDeleteNotification(recipient, event);
                case "FILE_CONFLICT" -> emailService.sendConflictNotification(recipient, event);
                default -> {
                    log.warn("Unknown eventType={} for eventId={} -- skipping", event.getEventType(), event.getEventId());
                    return;
                }
            }
        }catch(Exception ex){
            log.error("Failed to send email for eventId={} eventType={} -- leaving unprocessed for Kafka retry",
                    event.getEventId(), event.getEventType(), ex);
            return;
        }

        try{
            processedEventRepository.save(ProcessedEvent.builder().eventId(event.getEventId()).build());
        }catch(DataIntegrityViolationException ex){
            log.warn("ProcessedEvent {} was already saved by a concurrent delivery -- ignoring", event.getEventId());
        }
    }

    String resolveRecipient(String userId){
        if(devRecipient != null && !devRecipient.isBlank()){
            return devRecipient;
        }
        return userServiceClient.getEmailByUserId(userId);
    }
}