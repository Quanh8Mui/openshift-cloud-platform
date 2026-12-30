package com.garage.oto.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.garage.oto.domain.Quote;
import com.garage.oto.domain.QuoteLine;
import com.garage.oto.domain.QuoteLineType;
import com.garage.oto.domain.QuoteStatus;
import com.garage.oto.domain.RepairOrder;
import com.garage.oto.domain.RepairOrderStatus;
import com.garage.oto.domain.Role;
import com.garage.oto.domain.User;
import com.garage.oto.domain.Vehicle;
import com.garage.oto.dto.quote.QuoteDecisionRequest;
import com.garage.oto.dto.quote.QuoteResponse;
import com.garage.oto.repository.PartRepository;
import com.garage.oto.repository.QuoteRepository;
import com.garage.oto.repository.RepairOrderRepository;
import com.garage.oto.repository.ServiceCatalogRepository;
import com.garage.oto.web.ApiException;
import java.math.BigDecimal;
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
class QuoteServiceTest {

  @Mock
  private QuoteRepository quoteRepository;

  @Mock
  private RepairOrderRepository repairOrderRepository;

  @Mock
  private ServiceCatalogRepository serviceCatalogRepository;

  @Mock
  private PartRepository partRepository;

  @Mock
  private DocumentNumberService documentNumberService;

  @Mock
  private EmailService emailService;

  @InjectMocks
  private QuoteService quoteService;

  private User customer;
  private User staff;
  private Vehicle vehicle;
  private RepairOrder repairOrder;
  private Quote quote;

  @BeforeEach
  void setUp() {
    customer = new User();
    customer.setId(10L);
    customer.setEmail("customer@test.com");
    customer.setFullName("Khách Hàng A");
    customer.setRole(Role.CUSTOMER);

    staff = new User();
    staff.setId(20L);
    staff.setEmail("staff@test.com");
    staff.setFullName("KTV Khoa");
    staff.setRole(Role.STAFF);

    vehicle = new Vehicle();
    vehicle.setId(30L);
    vehicle.setLicensePlate("29A-88888");

    repairOrder = new RepairOrder();
    repairOrder.setId(40L);
    repairOrder.setCustomer(customer);
    repairOrder.setVehicle(vehicle);
    repairOrder.setStatus(RepairOrderStatus.QUOTING);

    quote = new Quote();
    quote.setId(50L);
    quote.setQuoteNumber("QU-20260915-001");
    quote.setRepairOrder(repairOrder);
    quote.setStatus(QuoteStatus.DRAFT);
    quote.setLaborTotal(new BigDecimal("300000"));
    quote.setPartsTotal(new BigDecimal("500000"));
    quote.setTaxRate(new BigDecimal("0.10"));
    quote.setTaxAmount(new BigDecimal("80000"));
    quote.setGrandTotal(new BigDecimal("880000"));

    QuoteLine line = new QuoteLine();
    line.setId(1L);
    line.setQuote(quote);
    line.setLineType(QuoteLineType.LABOR);
    line.setDescription("Tiền công thay dầu");
    line.setQuantity(new BigDecimal("1"));
    line.setUnitPrice(new BigDecimal("300000"));
    line.setLineTotal(new BigDecimal("300000"));
    quote.getLines().add(line);
  }

  @Test
  @DisplayName("sendToCustomer() should update status to SENT, RO to AWAITING_APPROVAL and call EmailService")
  void shouldSendQuoteToCustomerSuccessfully() {
    when(quoteRepository.findById(quote.getId())).thenReturn(Optional.of(quote));

    QuoteResponse res = quoteService.sendToCustomer(staff, quote.getId());

    assertThat(res).isNotNull();
    assertThat(quote.getStatus()).isEqualTo(QuoteStatus.SENT);
    assertThat(quote.getSentAt()).isNotNull();
    assertThat(repairOrder.getStatus()).isEqualTo(RepairOrderStatus.AWAITING_APPROVAL);

    verify(emailService).sendQuoteReadyEmail(
        eq("customer@test.com"),
        eq("Khách Hàng A"),
        eq("29A-88888"),
        eq("QU-20260915-001"),
        eq(quote.getGrandTotal()),
        eq(quote.getLaborTotal()),
        eq(quote.getPartsTotal())
    );
  }

  @Test
  @DisplayName("sendToCustomer() should throw BAD_REQUEST if quote has no lines")
  void shouldThrowWhenQuoteHasNoLines() {
    quote.getLines().clear();
    when(quoteRepository.findById(quote.getId())).thenReturn(Optional.of(quote));

    assertThatThrownBy(() -> quoteService.sendToCustomer(staff, quote.getId()))
        .isInstanceOf(ApiException.class)
        .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
        .hasMessageContaining("Quote has no lines");
  }

  @Test
  @DisplayName("approve() should set Quote APPROVED and RO IN_PROGRESS when customer is owner")
  void shouldApproveQuoteSuccessfully() {
    quote.setStatus(QuoteStatus.SENT);
    when(quoteRepository.findById(quote.getId())).thenReturn(Optional.of(quote));

    QuoteDecisionRequest req = new QuoteDecisionRequest("Đồng ý giá này", null);
    QuoteResponse res = quoteService.approve(customer, quote.getId(), req);

    assertThat(res).isNotNull();
    assertThat(quote.getStatus()).isEqualTo(QuoteStatus.APPROVED);
    assertThat(quote.getApprovedAt()).isNotNull();
    assertThat(quote.getCustomerResponseNote()).isEqualTo("Đồng ý giá này");
    assertThat(repairOrder.getStatus()).isEqualTo(RepairOrderStatus.IN_PROGRESS);
  }

  @Test
  @DisplayName("approve() should throw FORBIDDEN if caller is not the owner customer")
  void shouldThrowForbiddenWhenApprovingOtherCustomerQuote() {
    User anotherCustomer = new User();
    anotherCustomer.setId(999L);

    quote.setStatus(QuoteStatus.SENT);
    when(quoteRepository.findById(quote.getId())).thenReturn(Optional.of(quote));

    QuoteDecisionRequest req = new QuoteDecisionRequest("Đồng ý", null);
    assertThatThrownBy(() -> quoteService.approve(anotherCustomer, quote.getId(), req))
        .isInstanceOf(ApiException.class)
        .hasFieldOrPropertyWithValue("status", HttpStatus.FORBIDDEN);
  }

  @Test
  @DisplayName("reject() should set Quote REJECTED and RO back to QUOTING")
  void shouldRejectQuoteSuccessfully() {
    quote.setStatus(QuoteStatus.SENT);
    when(quoteRepository.findById(quote.getId())).thenReturn(Optional.of(quote));

    QuoteDecisionRequest req = new QuoteDecisionRequest("Chi phí cao quá", "Giá phụ tùng đắt");
    QuoteResponse res = quoteService.reject(customer, quote.getId(), req);

    assertThat(res).isNotNull();
    assertThat(quote.getStatus()).isEqualTo(QuoteStatus.REJECTED);
    assertThat(quote.getRejectedReason()).isEqualTo("Giá phụ tùng đắt");
    assertThat(repairOrder.getStatus()).isEqualTo(RepairOrderStatus.QUOTING);
  }
}
