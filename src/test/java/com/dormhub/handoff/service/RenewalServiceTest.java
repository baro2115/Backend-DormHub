package com.dormhub.handoff.service;

import com.dormhub.dto.request.*;
import com.dormhub.entity.*;
import com.dormhub.entity.enums.*;
import com.dormhub.exception.*;
import com.dormhub.handoff.TestData;
import com.dormhub.mapper.RenewalMapper;
import com.dormhub.repository.*;
import com.dormhub.service.*;
import java.time.YearMonth;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RenewalServiceTest {
    @Mock ContractRepository contracts;
    @Mock RenewalRequestRepository renewals;
    @Mock CheckoutRequestRepository checkouts;
    @Mock StudentRepository students;
    @Mock UserRepository users;
    @Mock NotificationService notifications;
    @Mock RoomAssignmentRepository assignments;
    @Mock RoomAssignmentService residence;
    RenewalService service;

    @BeforeEach
    void setUp() {
        service = new RenewalService(contracts, renewals, checkouts, students, users,
                new RenewalMapper(assignments), notifications, assignments, residence);
    }

    private Contract currentStay() {
        RoomAssignment assignment = TestData.assignment();
        when(residence.lockResidenceChange(1L, false)).thenReturn(assignment);
        return assignment.getContract();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 12})
    void validMonthsCreatePendingRequestWithoutChangingContract(int months) {
        Contract contract = currentStay(); var originalEnd = contract.getEndDate();
        when(assignments.existsByContract_ContractIdAndStatusIn(eq(40L), any())).thenReturn(true);
        when(renewals.save(any())).thenAnswer(call -> call.getArgument(0));
        RenewalCreateRequest request = new RenewalCreateRequest(); request.setMonths(months);
        var result = service.create(40L, request, 1L);
        assertEquals(RenewalStatus.PENDING, result.getStatus());
        assertEquals(YearMonth.from(originalEnd).plusMonths(months).atEndOfMonth().atTime(23, 59, 59), result.getRequestedEndDate());
        assertEquals(originalEnd, contract.getEndDate());
        verify(contracts, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 13})
    void invalidMonthCountDoesNotSave(int months) {
        currentStay();
        when(assignments.existsByContract_ContractIdAndStatusIn(eq(40L), any())).thenReturn(true);
        RenewalCreateRequest request = new RenewalCreateRequest(); request.setMonths(months);
        AppException error = assertThrows(AppException.class, () -> service.create(40L, request, 1L));
        assertEquals(ErrorCode.RENEWAL_END_DATE_INVALID, error.getErrorCode());
        verify(renewals, never()).save(any());
    }

    @Test
    void pendingContractCannotBeRenewed() {
        currentStay().setStatus(ContractStatus.PENDING);
        RenewalCreateRequest request = new RenewalCreateRequest(); request.setMonths(1);
        AppException error = assertThrows(AppException.class, () -> service.create(40L, request, 1L));
        assertEquals(ErrorCode.RENEWAL_INVALID_STATUS, error.getErrorCode());
        verify(renewals, never()).save(any());
    }

    @Test
    void openCheckoutBlocksRenewal() {
        currentStay();
        when(assignments.existsByContract_ContractIdAndStatusIn(eq(40L), any())).thenReturn(true);
        when(checkouts.existsByContract_ContractIdAndStatusIn(eq(40L), any())).thenReturn(true);
        RenewalCreateRequest request = new RenewalCreateRequest(); request.setMonths(1);
        AppException error = assertThrows(AppException.class, () -> service.create(40L, request, 1L));
        assertEquals(ErrorCode.RENEWAL_INVALID_STATUS, error.getErrorCode());
        verify(renewals, never()).save(any());
    }

    @Test
    void approvalChangesOnlyEndDateNotRoomRentOrDeposit() {
        Contract contract = TestData.contract(); Room room = contract.getRoom();
        var rent = contract.getMonthlyRent(); var deposit = contract.getDepositAmount();
        RenewalRequest renewal = new RenewalRequest(); renewal.setRenewalRequestId(90L);
        renewal.setContract(contract); renewal.setStatus(RenewalStatus.PENDING);
        renewal.setRequestedEndDate(YearMonth.from(contract.getEndDate()).plusMonths(3).atEndOfMonth().atTime(23, 59, 59));
        when(renewals.findByRenewalRequestIdForUpdate(90L)).thenReturn(Optional.of(renewal));
        when(contracts.findByContractIdForUpdate(40L)).thenReturn(Optional.of(contract));
        when(users.findById(99L)).thenReturn(Optional.of(TestData.user(99L, Role.MANAGER)));
        when(renewals.save(any())).thenAnswer(call -> call.getArgument(0));
        RenewalReviewRequest request = new RenewalReviewRequest(); request.setStatus(RenewalStatus.APPROVED);
        var result = service.review(90L, request, 99L);
        assertEquals(RenewalStatus.APPROVED, result.getStatus());
        assertEquals(renewal.getRequestedEndDate(), contract.getEndDate());
        assertSame(room, contract.getRoom());
        assertEquals(rent, contract.getMonthlyRent()); assertEquals(deposit, contract.getDepositAmount());
        assertEquals(DepositStatus.HELD, contract.getDepositStatus());
        verify(contracts).save(contract);
    }
}
