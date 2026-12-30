package com.garage.oto.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.garage.oto.domain.Booking;
import com.garage.oto.domain.BookingStatus;
import com.garage.oto.domain.Role;
import com.garage.oto.domain.ServiceCatalogItem;
import com.garage.oto.domain.User;
import com.garage.oto.domain.Vehicle;
import com.garage.oto.dto.booking.BookingRequest;
import com.garage.oto.dto.booking.BookingResponse;
import com.garage.oto.repository.BookingRepository;
import com.garage.oto.repository.QuoteRepository;
import com.garage.oto.repository.RepairOrderRepository;
import com.garage.oto.repository.ServiceCatalogRepository;
import com.garage.oto.web.ApiException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

  @Mock
  private BookingRepository bookingRepository;

  @Mock
  private ServiceCatalogRepository serviceCatalogRepository;

  @Mock
  private VehicleService vehicleService;

  @Mock
  private DocumentNumberService documentNumberService;

  @Mock
  private RepairOrderRepository repairOrderRepository;

  @Mock
  private QuoteRepository quoteRepository;

  @Mock
  private EmailService emailService;

  @InjectMocks
  private BookingService bookingService;

  private User customer;
  private Vehicle vehicle;

  @BeforeEach
  void setUp() {
    customer = new User();
    customer.setId(10L);
    customer.setEmail("customer@test.com");
    customer.setFullName("Nguyễn Văn Khách");
    customer.setRole(Role.CUSTOMER);

    vehicle = new Vehicle();
    vehicle.setId(20L);
    vehicle.setCustomer(customer);
    vehicle.setLicensePlate("30A-12345");
    vehicle.setBrand("Toyota");
    vehicle.setModel("Vios");
  }

  @Test
  @DisplayName("create() should succeed and trigger confirmation email")
  void shouldCreateBookingSuccessfully() {
    LocalDate tomorrow = LocalDate.now().plusDays(1);
    BookingRequest req = new BookingRequest(
        vehicle.getId(),
        null, null, null, null, null, null,
        1L,
        "Bảo dưỡng định kỳ",
        tomorrow,
        "08:00 - 09:30",
        "Thay dầu động cơ"
    );

    ServiceCatalogItem catalog = new ServiceCatalogItem();
    catalog.setId(1L);
    catalog.setName("Bảo dưỡng cấp 1");
    catalog.setBasePrice(new BigDecimal("500000"));

    when(vehicleService.getOwnedVehicle(customer, vehicle.getId())).thenReturn(vehicle);
    when(bookingRepository.existsActiveBookingForVehicleOnDate(vehicle.getId(), tomorrow)).thenReturn(false);
    when(serviceCatalogRepository.findById(1L)).thenReturn(Optional.of(catalog));
    when(documentNumberService.nextBookingNumber()).thenReturn("BK-20260915-001");

    BookingResponse res = bookingService.create(customer, req);

    assertThat(res).isNotNull();
    assertThat(res.bookingNumber()).isEqualTo("BK-20260915-001");
    assertThat(res.licensePlate()).isEqualTo("30A-12345");
    assertThat(res.status()).isEqualTo(BookingStatus.PENDING);

    verify(bookingRepository).save(any(Booking.class));
    verify(emailService).sendBookingConfirmedEmail(
        eq("customer@test.com"),
        eq("Nguyễn Văn Khách"),
        eq("30A-12345"),
        eq("Toyota Vios"),
        anyString(),
        eq("BK-20260915-001"),
        anyString(),
        eq("08:00 - 09:30")
    );
  }

  @Test
  @DisplayName("create() should throw CONFLICT when vehicle already has active booking on that date")
  void shouldThrowConflictWhenBookingDuplicate() {
    LocalDate tomorrow = LocalDate.now().plusDays(1);
    BookingRequest req = new BookingRequest(
        vehicle.getId(),
        null, null, null, null, null, null,
        null,
        "Sửa chữa chung",
        tomorrow,
        "09:30 - 11:00",
        null
    );

    when(vehicleService.getOwnedVehicle(customer, vehicle.getId())).thenReturn(vehicle);
    when(bookingRepository.existsActiveBookingForVehicleOnDate(vehicle.getId(), tomorrow)).thenReturn(true);

    assertThatThrownBy(() -> bookingService.create(customer, req))
        .isInstanceOf(ApiException.class)
        .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT)
        .hasMessageContaining("đã có lịch hẹn");
  }

  @Test
  @DisplayName("list() should return customer's bookings")
  void shouldListBookingsForCustomer() {
    Booking b = new Booking();
    b.setId(100L);
    b.setBookingNumber("BK-100");
    b.setCustomer(customer);
    b.setVehicle(vehicle);
    b.setStatus(BookingStatus.PENDING);
    b.setRequestedDate(LocalDate.now());

    when(bookingRepository.findByCustomerIdOrderByRequestedDateDescCreatedAtDesc(customer.getId()))
        .thenReturn(List.of(b));

    List<BookingResponse> res = bookingService.list(customer);

    assertThat(res).hasSize(1);
    assertThat(res.get(0).bookingNumber()).isEqualTo("BK-100");
  }
}
