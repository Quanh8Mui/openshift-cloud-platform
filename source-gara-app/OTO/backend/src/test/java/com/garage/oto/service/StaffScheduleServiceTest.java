package com.garage.oto.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.garage.oto.domain.Role;
import com.garage.oto.domain.StaffSchedule;
import com.garage.oto.domain.User;
import com.garage.oto.dto.schedule.StaffScheduleRequest;
import com.garage.oto.dto.schedule.StaffScheduleResponse;
import com.garage.oto.repository.StaffScheduleRepository;
import com.garage.oto.repository.UserRepository;
import com.garage.oto.web.ApiException;
import java.time.LocalTime;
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
class StaffScheduleServiceTest {

  @Mock
  private StaffScheduleRepository staffScheduleRepository;

  @Mock
  private UserRepository userRepository;

  @InjectMocks
  private StaffScheduleService staffScheduleService;

  private User staffUser;

  @BeforeEach
  void setUp() {
    staffUser = new User();
    staffUser.setId(10L);
    staffUser.setEmail("staff@garagepro.vn");
    staffUser.setFullName("KTV Nguyễn Văn Thợ");
    staffUser.setRole(Role.STAFF);
  }

  @Test
  @DisplayName("listForStaffId - trả về danh sách ca làm việc thành công")
  void listForStaffId_success() {
    when(userRepository.findById(10L)).thenReturn(Optional.of(staffUser));

    StaffSchedule schedule = new StaffSchedule();
    schedule.setId(1L);
    schedule.setStaff(staffUser);
    schedule.setDayOfWeek(1); // Thứ 2
    schedule.setStartTime(LocalTime.of(8, 0));
    schedule.setEndTime(LocalTime.of(17, 0));

    when(staffScheduleRepository.findByStaff_IdOrderByDayOfWeekAscStartTimeAsc(10L))
        .thenReturn(List.of(schedule));

    List<StaffScheduleResponse> result = staffScheduleService.listForStaffId(10L);

    assertThat(result).hasSize(1);
    assertThat(result.get(0).dayOfWeek()).isEqualTo(1);
    assertThat(result.get(0).startTime()).isEqualTo(LocalTime.of(8, 0));
    assertThat(result.get(0).endTime()).isEqualTo(LocalTime.of(17, 0));
  }

  @Test
  @DisplayName("upsertForStaffId - lưu thành công ca trực khi giờ hợp lệ")
  void upsertForStaffId_success() {
    when(userRepository.findById(10L)).thenReturn(Optional.of(staffUser));

    StaffScheduleRequest request =
        new StaffScheduleRequest(2, LocalTime.of(8, 30), LocalTime.of(17, 30));

    when(staffScheduleRepository.save(any(StaffSchedule.class)))
        .thenAnswer(invocation -> {
          StaffSchedule saved = invocation.getArgument(0);
          saved.setId(100L);
          return saved;
        });

    StaffScheduleResponse response = staffScheduleService.upsertForStaffId(10L, request);

    assertThat(response.id()).isEqualTo(100L);
    assertThat(response.dayOfWeek()).isEqualTo(2);
    assertThat(response.startTime()).isEqualTo(LocalTime.of(8, 30));
    assertThat(response.endTime()).isEqualTo(LocalTime.of(17, 30));
    verify(staffScheduleRepository).save(any(StaffSchedule.class));
  }

  @Test
  @DisplayName("upsertForStaffId - ném lỗi khi giờ bắt đầu sau giờ kết thúc")
  void upsertForStaffId_invalidTimes_throwsException() {
    StaffScheduleRequest request =
        new StaffScheduleRequest(2, LocalTime.of(18, 0), LocalTime.of(8, 0));

    assertThatThrownBy(() -> staffScheduleService.upsertForStaffId(10L, request))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> {
          ApiException apiEx = (ApiException) ex;
          assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        });

    verify(staffScheduleRepository, never()).save(any());
  }

  @Test
  @DisplayName("deleteForStaffId - xóa ca trực thành công khi ca thuộc về staff")
  void deleteForStaffId_success() {
    StaffSchedule schedule = new StaffSchedule();
    schedule.setId(5L);
    schedule.setStaff(staffUser);

    when(staffScheduleRepository.findById(5L)).thenReturn(Optional.of(schedule));

    staffScheduleService.deleteForStaffId(10L, 5L);

    verify(staffScheduleRepository).delete(schedule);
  }

  @Test
  @DisplayName("deleteForStaffId - ném lỗi khi ca trực không thuộc về staff đó")
  void deleteForStaffId_wrongStaff_throwsException() {
    User otherStaff = new User();
    otherStaff.setId(99L);

    StaffSchedule schedule = new StaffSchedule();
    schedule.setId(5L);
    schedule.setStaff(otherStaff);

    when(staffScheduleRepository.findById(5L)).thenReturn(Optional.of(schedule));

    assertThatThrownBy(() -> staffScheduleService.deleteForStaffId(10L, 5L))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> {
          ApiException apiEx = (ApiException) ex;
          assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        });

    verify(staffScheduleRepository, never()).delete(any());
  }
}
