package com.dormhub.handoff.service;

import com.dormhub.dto.request.DormApplicationRequest;
import com.dormhub.entity.*;
import com.dormhub.entity.enums.*;
import com.dormhub.exception.*;
import com.dormhub.handoff.TestData;
import com.dormhub.mapper.DormApplicationMapper;
import com.dormhub.repository.*;
import com.dormhub.service.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DormApplicationServiceTest {
    @Mock DormApplicationRepository dormApplicationRepository;
    @Mock ContractRepository contractRepository;
    @Mock InvoiceRepository invoiceRepository;
    @Mock StudentRepository studentRepository;
    @Mock RoomRepository roomRepository;
    @Mock UserRepository userRepository;
    @Mock ContractService contractService;
    @Mock NotificationService notificationService;
    @Mock RoomStatusService roomStatusService;
    @Mock RoomAssignmentRepository roomAssignmentRepository;
    @Mock CheckoutRequestRepository checkoutRequestRepository;
    @Spy DormApplicationMapper dormApplicationMapper = new DormApplicationMapper();
    @InjectMocks DormApplicationService service;

    private DormApplicationRequest request() {
        DormApplicationRequest request = new DormApplicationRequest();
        request.setRoomId(30L); request.setContractAccepted(true); request.setNote("  Nguyện vọng demo  ");
        return request;
    }

    private Student allowStudent() {
        Student student = TestData.student();
        when(studentRepository.findByUserIdForUpdate(1L)).thenReturn(Optional.of(student));
        return student;
    }

    @Test
    void validProfileCreatesPendingApplicationNotAContract() {
        Student student = allowStudent(); Room room = TestData.room();
        when(roomRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(room));
        when(dormApplicationRepository.save(any())).thenAnswer(call -> {
            DormApplication entity = call.getArgument(0); entity.setId(70L); return entity;
        });
        var result = service.submit(1L, request());
        assertEquals(70L, result.id());
        assertEquals(DormApplicationStatus.PENDING, result.status());
        assertEquals(30L, result.requestedRoomId());
        ArgumentCaptor<DormApplication> saved = ArgumentCaptor.forClass(DormApplication.class);
        verify(dormApplicationRepository).save(saved.capture());
        assertSame(student, saved.getValue().getStudent());
        assertEquals("Nguyện vọng demo", saved.getValue().getNote());
        verifyNoInteractions(contractService);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(booleans = false)
    void acceptanceIsRequiredBeforeReadingStudent(Boolean accepted) {
        DormApplicationRequest request = request(); request.setContractAccepted(accepted);
        AppException error = assertThrows(AppException.class, () -> service.submit(1L, request));
        assertEquals(ErrorCode.DORM_APPLICATION_CONTRACT_NOT_ACCEPTED, error.getErrorCode());
        verifyNoInteractions(studentRepository, roomRepository, contractService);
        verify(dormApplicationRepository, never()).save(any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "123", "abcdefghijkl", "1234567890123"})
    void invalidCicStopsSubmission(String cic) {
        allowStudent().setCic(cic);
        AppException error = assertThrows(AppException.class, () -> service.submit(1L, request()));
        assertEquals(ErrorCode.STUDENT_PROFILE_INCOMPLETE, error.getErrorCode());
        verifyNoInteractions(roomRepository, contractService);
        verify(dormApplicationRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"studentCode", "dateOfBirth", "address"})
    void incompleteProfileIsRejected(String field) {
        Student student = allowStudent();
        switch (field) {
            case "studentCode" -> student.setStudentCode(" ");
            case "dateOfBirth" -> student.setDateOfBirth(null);
            case "address" -> student.setAddress(" ");
            default -> throw new AssertionError(field);
        }
        AppException error = assertThrows(AppException.class, () -> service.submit(1L, request()));
        assertEquals(ErrorCode.STUDENT_PROFILE_INCOMPLETE, error.getErrorCode());
        verify(dormApplicationRepository, never()).save(any());
    }

    @Test
    void anOpenApplicationPreventsDuplicateSubmission() {
        allowStudent();
        when(dormApplicationRepository.existsByStudentIdAndStatusIn(eq(10L), any())).thenReturn(true);
        AppException error = assertThrows(AppException.class, () -> service.submit(1L, request()));
        assertEquals(ErrorCode.DORM_APPLICATION_ALREADY_ACTIVE, error.getErrorCode());
        verifyNoInteractions(roomRepository, contractService);
    }

    @Test
    void currentAssignmentAlsoPreventsSubmission() {
        allowStudent();
        when(roomAssignmentRepository.existsByStudent_IdAndStatusIn(eq(10L), any())).thenReturn(true);
        AppException error = assertThrows(AppException.class, () -> service.submit(1L, request()));
        assertEquals(ErrorCode.DORM_APPLICATION_ALREADY_ACTIVE, error.getErrorCode());
        verify(dormApplicationRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"full", "gender", "maintenance"})
    void invalidRoomCannotBeSelected(String invalid) {
        allowStudent(); Room room = TestData.room();
        if (invalid.equals("full")) room.setCurrentOccupancy(room.getCapacity());
        if (invalid.equals("gender")) room.getBuilding().setGenderRestriction(Gender.FEMALE);
        if (invalid.equals("maintenance")) room.setStatus(RoomStatus.MAINTENANCE);
        when(roomRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(room));
        AppException error = assertThrows(AppException.class, () -> service.submit(1L, request()));
        ErrorCode expected = switch (invalid) {
            case "full" -> ErrorCode.ROOM_FULL;
            case "gender" -> ErrorCode.ROOM_GENDER_POLICY_MISMATCH;
            default -> ErrorCode.ROOM_NOT_AVAILABLE;
        };
        assertEquals(expected, error.getErrorCode());
        verify(dormApplicationRepository, never()).save(any());
    }

    @Test
    void unknownRoomIsNotPersisted() {
        allowStudent();
        AppException error = assertThrows(AppException.class, () -> service.submit(1L, request()));
        assertEquals(ErrorCode.ROOM_NOT_FOUND, error.getErrorCode());
        verify(dormApplicationRepository, never()).save(any());
    }
}
