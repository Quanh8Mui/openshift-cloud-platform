package com.garage.oto.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.garage.oto.domain.Part;
import com.garage.oto.domain.PartsRequest;
import com.garage.oto.domain.PartsRequestLine;
import com.garage.oto.domain.PartsRequestStatus;
import com.garage.oto.domain.RepairOrder;
import com.garage.oto.domain.User;
import com.garage.oto.dto.parts.PartsRequestResponse;
import com.garage.oto.dto.parts.PartsRequestReviewRequest;
import com.garage.oto.repository.PartRepository;
import com.garage.oto.repository.PartsRequestRepository;
import com.garage.oto.repository.RepairOrderRepository;
import com.garage.oto.web.ApiException;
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
class PartsRequestServiceTest {

  @Mock
  private PartsRequestRepository partsRequestRepository;

  @Mock
  private RepairOrderRepository repairOrderRepository;

  @Mock
  private PartRepository partRepository;

  @Mock
  private DocumentNumberService documentNumberService;

  @InjectMocks
  private PartsRequestService partsRequestService;

  private RepairOrder repairOrder;
  private User staff;
  private Part part;
  private PartsRequest partsRequest;
  private PartsRequestLine requestLine;

  @BeforeEach
  void setUp() {
    repairOrder = new RepairOrder();
    repairOrder.setId(100L);

    staff = new User();
    staff.setId(10L);

    part = new Part();
    part.setId(1L);
    part.setSku("OIL-5W30");
    part.setName("Dầu nhớt Total 5W-30");
    part.setQuantityOnHand(10);
    part.setMinStock(3);

    partsRequest = new PartsRequest();
    partsRequest.setId(50L);
    partsRequest.setRequestNumber("PR-20260915-001");
    partsRequest.setRepairOrder(repairOrder);
    partsRequest.setRequestedByStaff(staff);
    partsRequest.setStatus(PartsRequestStatus.PENDING);

    requestLine = new PartsRequestLine();
    requestLine.setId(1L);
    requestLine.setPartsRequest(partsRequest);
    requestLine.setPart(part);
    requestLine.setQuantityRequested(4);
    requestLine.setQuantityIssued(0);

    partsRequest.getLines().add(requestLine);
  }

  @Test
  @DisplayName("approve() should set status to APPROVED")
  void shouldApprovePartsRequest() {
    when(partsRequestRepository.findWithRelationsById(partsRequest.getId()))
        .thenReturn(Optional.of(partsRequest));

    PartsRequestReviewRequest req = new PartsRequestReviewRequest("Đồng ý cấp phụ tùng");
    PartsRequestResponse res = partsRequestService.approve(partsRequest.getId(), req);

    assertThat(res).isNotNull();
    assertThat(partsRequest.getStatus()).isEqualTo(PartsRequestStatus.APPROVED);
    assertThat(partsRequest.getAdminNote()).isEqualTo("Đồng ý cấp phụ tùng");
  }

  @Test
  @DisplayName("fulfill() should deduct stock when inventory is sufficient")
  void shouldFulfillAndDeductStockSuccessfully() {
    partsRequest.setStatus(PartsRequestStatus.APPROVED);
    when(partsRequestRepository.findWithRelationsById(partsRequest.getId()))
        .thenReturn(Optional.of(partsRequest));

    PartsRequestReviewRequest req = new PartsRequestReviewRequest("Đã xuất kho");
    PartsRequestResponse res = partsRequestService.fulfill(partsRequest.getId(), req);

    assertThat(res).isNotNull();
    assertThat(partsRequest.getStatus()).isEqualTo(PartsRequestStatus.FULFILLED);
    assertThat(partsRequest.getFulfilledAt()).isNotNull();
    // 10 on hand - 4 requested = 6 remaining
    assertThat(part.getQuantityOnHand()).isEqualTo(6);
    assertThat(requestLine.getQuantityIssued()).isEqualTo(4);
  }

  @Test
  @DisplayName("fulfill() should throw BAD_REQUEST when stock is insufficient")
  void shouldThrowWhenStockInsufficient() {
    part.setQuantityOnHand(2); // Only 2 in stock, but 4 requested
    partsRequest.setStatus(PartsRequestStatus.APPROVED);

    when(partsRequestRepository.findWithRelationsById(partsRequest.getId()))
        .thenReturn(Optional.of(partsRequest));

    PartsRequestReviewRequest req = new PartsRequestReviewRequest("Xuất kho");
    assertThatThrownBy(() -> partsRequestService.fulfill(partsRequest.getId(), req))
        .isInstanceOf(ApiException.class)
        .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
        .hasMessageContaining("Insufficient stock for part: OIL-5W30");

    // Stock must not change
    assertThat(part.getQuantityOnHand()).isEqualTo(2);
  }

  @Test
  @DisplayName("reject() should set status to REJECTED and keep stock intact")
  void shouldRejectPartsRequest() {
    when(partsRequestRepository.findWithRelationsById(partsRequest.getId()))
        .thenReturn(Optional.of(partsRequest));

    PartsRequestReviewRequest req = new PartsRequestReviewRequest("Tạm thời hết hàng");
    PartsRequestResponse res = partsRequestService.reject(partsRequest.getId(), req);

    assertThat(res).isNotNull();
    assertThat(partsRequest.getStatus()).isEqualTo(PartsRequestStatus.REJECTED);
    assertThat(partsRequest.getAdminNote()).isEqualTo("Tạm thời hết hàng");
    assertThat(part.getQuantityOnHand()).isEqualTo(10);
  }
}
