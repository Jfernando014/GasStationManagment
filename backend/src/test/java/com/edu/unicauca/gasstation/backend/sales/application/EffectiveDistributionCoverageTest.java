package com.edu.unicauca.gasstation.backend.sales.application;
import com.edu.unicauca.gasstation.backend.shifts.daystaff.DayStaff;
import com.edu.unicauca.gasstation.backend.shifts.catalog.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
class EffectiveDistributionCoverageTest {
 @Test void customSupportAndAppliedNoveltiesComeFromTheEffectiveMember() {
  var date=LocalDate.of(2026,8,3); var worker=UUID.randomUUID();
  var member=DayStaff.Member.of(worker,"TEST ONLY","AP_18-24","DIA",List.of(new ShiftCodeInfo.Segment(18,24)),6,new RoleInfo(UUID.randomUUID(),"APOYO",3),new DayStaff.Novelty(DayStaff.NoveltyType.SHIFT_CHANGE,null,null,"TEST ONLY"));
  var day=new DayStaff(date,List.of(member),List.of(),DayStaff.Step1Status.CONFIRMED,true,List.of());
  var result=EffectiveDistributionCoverage.resolve(date,date,List.of(day)).getFirst();
  assertThat(result.assignment().shiftCode()).isEqualTo("AP_18-24"); assertThat(result.assignment().support()).isTrue(); assertThat(result.hours()).containsExactlyInAnyOrder(18,19,20,21,22,23);
  var pending=new DayStaff(date,List.of(member),List.of(),DayStaff.Step1Status.PENDING,false,List.of());
  assertThatThrownBy(()->EffectiveDistributionCoverage.resolve(date,date,List.of(pending))).isInstanceOf(IllegalArgumentException.class);
 }
}
