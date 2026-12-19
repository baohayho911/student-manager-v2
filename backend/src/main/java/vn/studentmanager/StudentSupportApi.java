package vn.studentmanager;

import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class StudentSupportApi {
  private final StudentSupport support;
  private final Attendance attendance;

  StudentSupportApi(StudentSupport support, Attendance attendance) {
    this.support = support;
    this.attendance = attendance;
  }

  @GetMapping({"/advising/terms", "/student-support/terms"})
  Object terms() {
    return support.terms();
  }

  @GetMapping("/advising/classes")
  Object classes(@AuthenticationPrincipal LoginUser user) {
    return support.classes(user);
  }

  @GetMapping("/advising/classes/{id}")
  Object classTerm(@AuthenticationPrincipal LoginUser user, @PathVariable long id,
      @RequestParam long semesterId) {
    return support.classTerm(user, id, semesterId);
  }

  @GetMapping({"/advising/plans/{id}", "/student-support/plans/{id}"})
  Object plan(@AuthenticationPrincipal LoginUser user, @PathVariable long id) {
    return support.planSections(user, id);
  }

  @PutMapping("/advising/plans/{id}")
  void review(@AuthenticationPrincipal LoginUser user, @PathVariable long id,
      @RequestBody Map<String, Object> body) {
    support.review(user, id, body);
  }

  @PostMapping("/advising/students/{id}/warnings")
  void warn(@AuthenticationPrincipal LoginUser user, @PathVariable long id,
      @RequestParam long semesterId, @RequestBody Map<String, Object> body) {
    support.warn(user, id, semesterId, body);
  }

  @PutMapping("/advising/students/{id}/conduct")
  void conduct(@AuthenticationPrincipal LoginUser user, @PathVariable long id,
      @RequestParam long semesterId, @RequestBody Map<String, Object> body) {
    support.conduct(user, id, semesterId, body);
  }

  @GetMapping("/student-support")
  Object studentTerm(@AuthenticationPrincipal LoginUser user, @RequestParam long semesterId) {
    return support.studentTerm(user, semesterId);
  }

  @PostMapping("/student-support/plans")
  void submit(@AuthenticationPrincipal LoginUser user, @RequestParam long semesterId,
      @RequestBody Map<String, Object> body) {
    support.submit(user, semesterId, body);
  }

  @GetMapping("/attendance/sections/{id}")
  Object sessions(@AuthenticationPrincipal LoginUser user, @PathVariable long id) {
    return attendance.sessions(user, id);
  }

  @PostMapping("/attendance/sections/{id}")
  Object create(@AuthenticationPrincipal LoginUser user, @PathVariable long id,
      @RequestBody Map<String, Object> body) {
    return Map.of("id", attendance.create(user, id, body));
  }

  @GetMapping("/attendance/sections/{id}/summary")
  Object attendanceSummary(@AuthenticationPrincipal LoginUser user, @PathVariable long id) {
    return attendance.summary(user, id);
  }

  @PutMapping("/attendance/sections/{id}/policy")
  void attendancePolicy(@AuthenticationPrincipal LoginUser user, @PathVariable long id,
      @RequestBody Map<String, Object> body) {
    attendance.savePolicy(user, id, body);
  }

  @PutMapping("/attendance/sessions/{id}/periods")
  void attendancePeriods(@AuthenticationPrincipal LoginUser user, @PathVariable long id,
      @RequestBody Map<String, Object> body) {
    attendance.updatePeriods(user, id, body);
  }

  @GetMapping("/attendance/sessions/{id}")
  Object entries(@AuthenticationPrincipal LoginUser user, @PathVariable long id) {
    return attendance.entries(user, id);
  }

  @PutMapping("/attendance/sessions/{id}")
  void save(@AuthenticationPrincipal LoginUser user, @PathVariable long id,
      @RequestBody List<Attendance.Entry> body) {
    attendance.save(user, id, body);
  }
}
