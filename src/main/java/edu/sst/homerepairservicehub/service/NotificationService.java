package edu.sst.homerepairservicehub.service;

import edu.sst.homerepairservicehub.dto.NotificationResponse;
import edu.sst.homerepairservicehub.entity.Account;
import edu.sst.homerepairservicehub.entity.Notification;
import edu.sst.homerepairservicehub.repository.NotificationRepository;
import edu.sst.homerepairservicehub.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotificationService {
    private final NotificationRepository repository;
    private final CurrentUser currentUser;

    public NotificationService(NotificationRepository repository, CurrentUser currentUser) {
        this.repository = repository;
        this.currentUser = currentUser;
    }

    @Transactional
    public void notify(Account recipient, String eventType, String message) {
        Notification notification = new Notification();
        notification.setRecipient(recipient);
        notification.setEventType(eventType);
        notification.setMessage(message);
        repository.save(notification);
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> mine() {
        return repository.findByRecipient_EmailIgnoreCaseOrderByCreatedAtDesc(currentUser.email())
                .stream()
                .map(item -> new NotificationResponse(item.getId(), item.getMessage(), item.getEventType(),
                        item.getCreatedAt(), item.isRead()))
                .toList();
    }
}
