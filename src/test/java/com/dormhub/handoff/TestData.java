package com.dormhub.handoff;

import com.dormhub.entity.*;
import com.dormhub.entity.enums.*;
import java.math.BigDecimal;
import java.time.*;

/** Synthetic objects only: no persistence, real credentials or external clients. */
public final class TestData {
    private TestData() { }

    public static User user(long id, Role role) {
        User user = new User();
        user.setId(id);
        user.setUsername("unit-" + id);
        user.setEmail("unit" + id + "@example.invalid");
        user.setFullName("Sinh viên kiểm thử");
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        return user;
    }

    public static Student student() {
        Student student = new Student();
        student.setId(10L);
        student.setUser(user(1L, Role.STUDENT));
        student.setFullName("Sinh viên kiểm thử");
        student.setStudentCode("89000001");
        student.setCic("000089000001");
        student.setGender(Gender.MALE);
        student.setDateOfBirth(LocalDate.of(2003, 1, 1));
        student.setAddress("Địa chỉ mô phỏng");
        return student;
    }

    public static Room room() {
        Building building = new Building();
        building.setId(20L);
        building.setName("Tòa kiểm thử");
        building.setBuildingCode("UNIT");
        building.setGenderRestriction(Gender.MALE);
        Room room = new Room();
        room.setId(30L);
        room.setBuilding(building);
        room.setRoomNumber("UNIT-101");
        room.setCapacity(4);
        room.setCurrentOccupancy(0);
        room.setPricePerMonth(new BigDecimal("1200000"));
        room.setStatus(RoomStatus.AVAILABLE);
        return room;
    }

    public static Contract contract() {
        Contract contract = new Contract();
        contract.setContractId(40L);
        contract.setStudent(student());
        contract.setRoom(room());
        contract.setMonthlyRent(new BigDecimal("1200000"));
        contract.setDepositAmount(new BigDecimal("1200000"));
        contract.setDepositStatus(DepositStatus.HELD);
        contract.setStartDate(LocalDate.of(2026, 1, 1).atStartOfDay());
        contract.setEndDate(LocalDate.of(2026, 12, 31).atTime(23, 59, 59));
        contract.setStatus(ContractStatus.ACTIVE);
        return contract;
    }

    public static RoomAssignment assignment() {
        Contract contract = contract();
        RoomAssignment assignment = new RoomAssignment();
        assignment.setAssignmentId(50L);
        assignment.setContract(contract);
        assignment.setStudent(contract.getStudent());
        assignment.setRoom(contract.getRoom());
        assignment.setStatus(RoomAssignmentStatus.CHECKED_IN);
        assignment.setCheckInAt(contract.getStartDate());
        return assignment;
    }

    public static Invoice invoice() {
        Invoice invoice = new Invoice();
        invoice.setInvoiceId(60L);
        invoice.setContract(contract());
        invoice.setInvoiceType(InvoiceType.ROOM_FEE);
        invoice.setBillingMonth(YearMonth.of(2026, 11));
        invoice.setStatus(InvoiceStatus.UNPAID);
        invoice.setTotalAmount(new BigDecimal("1200000"));
        return invoice;
    }

    public static MeterReading reading() {
        MeterReading reading = new MeterReading();
        reading.setStatus(ReadingStatus.CONFIRMED);
        reading.setElectricityOld(new BigDecimal("100"));
        reading.setElectricityNew(new BigDecimal("120"));
        reading.setElectricityPrice(new BigDecimal("3500"));
        reading.setWaterOld(new BigDecimal("10"));
        reading.setWaterNew(new BigDecimal("15"));
        reading.setWaterPrice(new BigDecimal("12000"));
        return reading;
    }

    public static DormApplication application() {
        DormApplication application = new DormApplication();
        application.setId(70L);
        application.setStudent(student());
        application.setRequestedRoom(room());
        application.setStatus(DormApplicationStatus.PENDING);
        return application;
    }
}
