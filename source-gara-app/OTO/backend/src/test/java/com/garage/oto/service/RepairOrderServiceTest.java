package com.garage.oto.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.garage.oto.domain.Booking;
import com.garage.oto.domain.BookingStatus;
import com.garage.oto.domain.RepairOrder;
import com.garage.oto.domain.RepairOrderStatus;
import com.garage.oto.domain.RepairProgressEvent;
import com.garage.oto.domain.Role;
import com.garage.oto.domain.User;
import com.garage.oto.domain.Vehicle;
import com.garage.oto.dto.repair.RepairOrderResponse;
import com.garage.oto.dto.repair.RepairProgressRequest;
import com.garage.oto.dto.repair.RepairStatusUpdateRequest;
import com.garage.oto.repository.BookingRepository;
import com.garage.oto.repository.RepairOrderRepository;
import com.garage.oto.repository.RepairProgressEventRepository;
import com.garage.oto.repository.UserRepository;
import com.garage.oto.repository.VehicleRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RepairOrderServiceTest {

  @Mock
  private RepairOrderRepository repairOrderRepository;

  @Mock
  private RepairProgressEventRepository progressEventRepository;

  @Mock
  private BookingRepository bookingRepository;

  @Mock
  private VehicleRepository vehicleRepository;

  @Mock
  private UserRepository userRepository;

  @Mock
  private DocumentNumberService documentNumberService;

  @Mock
  private EmailService emailService;

  @InjectMocks
  private RepairOrderService repairOrderService;

  private User staff;
  private User customer;
  private Vehicle vehicle;
  private Booking booking;
  private RepairOrder repairOrder;

  @BeforeEach
  void setUp() {
    staff = new User();
    staff.setId(10L);
    staff.setFullName("KTV Hoàng");
    staff.setRole(Role.STAFF);

    customer = new User();
    customer.setId(20L);
    customer.setEmail("customer@test.com");
    customer.setFullName("Anh Hùng");

    vehicle = new Vehicle();
    vehicle.setId(30L);
    vehicle.setLicensePlate("51F-12345");

    booking = new Booking();
    booking.setId(40L);
    booking.setStatus(BookingStatus.CONFIRMED);

    repairOrder = new RepairOrder();
    repairOrder.setId(50L);
    repairOrder.setOrderNumber("RO-20260915-001");
    repairOrder.setCustomer(customer);
    repairOrder.setVehicle(vehicle);
    repairOrder.setBooking(booking);
    repairOrder.setStatus(RepairOrderStatus.INTAKE);
  }

  @Test
  @DisplayName("updateStatus() should update RO status and trigger email")
  void shouldUpdateStatusSuccessfully() {
    when(repairOrderRepository.findById(repairOrder.getId())).thenReturn(Optional.of(repairOrder));

    RepairStatusUpdateRequest req = new RepairStatusUpdateRequest(
        RepairOrderStatus.IN_PROGRESS,
        "Đang tiến hành thay dầu và lọc gió"
    );

    RepairOrderResponse res = repairOrderService.updateStatus(staff, repairOrder.getId(), req);

    assertThat(res).isNotNull();
    assertThat(repairOrder.getStatus()).isEqualTo(RepairOrderStatus.IN_PROGRESS);
    assertThat(repairOrder.getProgressNotes()).isEqualTo("Đang tiến hành thay dầu và lọc gió");

    verify(progressEventRepository).save(any(RepairProgressEvent.class));
    verify(emailService).sendRepairProgressEmail(
        eq("customer@test.com"),
        eq("Anh Hùng"),
        eq("51F-12345"),
        eq("RO-20260915-001"),
        eq("IN_PROGRESS"),
        eq("Cập nhật trạng thái: IN_PROGRESS")
    );
  }

  @Test
  @DisplayName("updateStatus() to DELIVERED should mark associated booking as COMPLETED")
  void shouldMarkBookingCompletedWhenDelivered() {
    when(repairOrderRepository.findById(repairOrder.getId())).thenReturn(Optional.of(repairOrder));

    RepairStatusUpdateRequest req = new RepairStatusUpdateRequest(
        RepairOrderStatus.DELIVERED,
        "Đã bàn giao xe cho khách"
    );

    repairOrderService.updateStatus(staff, repairOrder.getId(), req);

    assertThat(repairOrder.getStatus()).isEqualTo(RepairOrderStatus.DELIVERED);
    assertThat(booking.getStatus()).isEqualTo(BookingStatus.COMPLETED);
  }

  @Test
  @DisplayName("addProgress() should save progress event and trigger progress email")
  void shouldAddProgressEvent() {
    when(repairOrderRepository.findById(repairOrder.getId())).thenReturn(Optional.of(repairOrder));

    RepairProgressRequest req = new RepairProgressRequest(
        "Đã cân bằng động 4 bánh xong",
        "Cân mâm bấm chì"
    );

    repairOrderService.addProgress(staff, repairOrder.getId(), req);

    verify(progressEventRepository).save(any(RepairProgressEvent.class));
    verify(emailService).sendRepairProgressEmail(
        eq("customer@test.com"),
        eq("Anh Hùng"),
        eq("51F-12345"),
        eq("RO-20260915-001"),
        eq("Cân mâm bấm chì"),
        eq("Đã cân bằng động 4 bánh xong")
    );
  }
}
