package com.dormhub.handoff.service;

import com.dormhub.dto.request.*;
import com.dormhub.entity.*;
import com.dormhub.entity.enums.*;
import com.dormhub.exception.*;
import com.dormhub.handoff.TestData;
import com.dormhub.mapper.MaintenanceMapper;
import com.dormhub.repository.*;
import com.dormhub.service.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MaintenanceServiceTest {
    @Mock MaintenanceRepository maintenanceRepository;
    @Mock StudentRepository studentRepository;
    @Mock ContractRepository contractRepository;
    @Mock DormApplicationRepository dormApplicationRepository;
    @Mock RoomRepository roomRepository;
    @Mock RoomAssignmentRepository roomAssignmentRepository;
    @Mock UserRepository userRepository;
    @Mock NotificationService notificationService;
    @Mock RoomStatusService roomStatusService;
    @Spy MaintenanceMapper maintenanceMapper = new MaintenanceMapper();
    @InjectMocks MaintenanceService service;

    private MaintenanceCreateRequest createRequest() {
        MaintenanceCreateRequest request = new MaintenanceCreateRequest();
        request.setTitle("  Đèn không sáng  "); request.setDescription("  Kiểm tra giúp sinh viên  ");
        request.setPriority(MaintenancePriority.MEDIUM); request.setType(MaintenanceType.LIGHTING);
        return request;
    }

    private MaintenanceRequest existing(MaintenanceStatus status) {
        MaintenanceRequest request = MaintenanceRequest.builder().id(100L).student(TestData.student())
                .room(TestData.room()).title("Đèn").maintenanceStatus(status).build();
        when(maintenanceRepository.findById(100L)).thenReturn(Optional.of(request));
        return request;
    }

    @Test
    void checkedInStudentCreatesPendingReportWithoutImage() {
        RoomAssignment assignment = TestData.assignment();
        when(studentRepository.findByUserId(1L)).thenReturn(Optional.of(assignment.getStudent()));
        when(roomAssignmentRepository.findFirstByStudent_IdAndStatusOrderByAssignmentIdDesc(10L, RoomAssignmentStatus.CHECKED_IN))
                .thenReturn(Optional.of(assignment));
        when(maintenanceRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        var result = service.create(createRequest(), 1L);
        assertEquals(MaintenanceStatus.PENDING, result.getStatus());
        assertEquals(30L, result.getRoomId()); assertNull(result.getImageUrl());
        assertEquals("Đèn không sáng", result.getTitle());
        assertEquals("Kiểm tra giúp sinh viên", result.getDescription());
        verify(studentRepository).save(assignment.getStudent());
    }

    @Test
    void absenceOfCheckedInAssignmentBlocksReport() {
        when(studentRepository.findByUserId(1L)).thenReturn(Optional.of(TestData.student()));
        AppException error = assertThrows(AppException.class, () -> service.create(createRequest(), 1L));
        assertEquals(ErrorCode.STUDENT_NOT_IN_ANY_ROOM, error.getErrorCode());
        verify(maintenanceRepository, never()).save(any());
        verifyNoInteractions(notificationService);
    }

    @ParameterizedTest
    @CsvSource({"PENDING,COMPLETED", "COMPLETED,IN_PROGRESS", "REJECTED,PENDING", "IN_PROGRESS,PENDING"})
    void invalidTransitionKeepsOriginalStatus(MaintenanceStatus current, MaintenanceStatus target) {
        MaintenanceRequest entity = existing(current);
        MaintenanceStatusUpdateRequest request = new MaintenanceStatusUpdateRequest(); request.setStatus(target);
        AppException error = assertThrows(AppException.class, () -> service.updateStatus(100L, request));
        assertEquals(ErrorCode.MAINTENANCE_INVALID_STATUS, error.getErrorCode());
        assertEquals(current, entity.getMaintenanceStatus());
        verify(maintenanceRepository, never()).save(any());
    }

    @Test
    void rejectionRequiresReasonAndDoesNotSave() {
        existing(MaintenanceStatus.PENDING);
        MaintenanceStatusUpdateRequest request = new MaintenanceStatusUpdateRequest(); request.setStatus(MaintenanceStatus.REJECTED);
        AppException error = assertThrows(AppException.class, () -> service.updateStatus(100L, request));
        assertEquals(ErrorCode.REJECTION_REASON_REQUIRED, error.getErrorCode());
        verify(maintenanceRepository, never()).save(any());
    }

    @Test
    void completionRecordsResolvedAtAndNotifiesOwner() {
        MaintenanceRequest entity = existing(MaintenanceStatus.IN_PROGRESS);
        when(maintenanceRepository.save(entity)).thenReturn(entity);
        MaintenanceStatusUpdateRequest request = new MaintenanceStatusUpdateRequest(); request.setStatus(MaintenanceStatus.COMPLETED);
        var response = service.updateStatus(100L, request);
        assertEquals(MaintenanceStatus.COMPLETED, response.getStatus()); assertNotNull(entity.getResolvedAt());
        verify(notificationService).sendNotification(eq(NotificationType.MAINTENANCE_STATUS_CHANGED), anyString(), anyString(), eq(100L), eq(1L));
    }

    @Test
    void repeatingSameStatusDoesNotSendDuplicateNotification() {
        existing(MaintenanceStatus.COMPLETED);
        MaintenanceStatusUpdateRequest request = new MaintenanceStatusUpdateRequest(); request.setStatus(MaintenanceStatus.COMPLETED);
        assertEquals(MaintenanceStatus.COMPLETED, service.updateStatus(100L, request).getStatus());
        verify(maintenanceRepository, never()).save(any()); verifyNoInteractions(notificationService);
    }
}
