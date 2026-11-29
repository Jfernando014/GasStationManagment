package com.edu.unicauca.gasstation.backend.sales.application;
import com.edu.unicauca.gasstation.backend.shifts.daystaff.DayStaff;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.DistributionCalculation.*;
import java.time.LocalDate;
import java.util.*;
/** Exact effective dates, roles, custom hours and applied novelties. Never substitutes planning for attendance. */
public final class EffectiveDistributionCoverage {
 private EffectiveDistributionCoverage() { }
 public static List<Coverage> resolve(LocalDate from,LocalDate to,List<DayStaff> days) {
  if(days==null||days.size()!=java.time.temporal.ChronoUnit.DAYS.between(from,to)+1) throw new IllegalArgumentException("EFFECTIVE_STAFF_INCOMPLETE");
  var dates=new HashSet<LocalDate>(); var result=new ArrayList<Coverage>();
  for(var day:days) {
   if(day==null||day.date().isBefore(from)||day.date().isAfter(to)||!dates.add(day.date())||day.step1Status()!=DayStaff.Step1Status.CONFIRMED||!day.noveltiesApplied()) throw new IllegalArgumentException("EFFECTIVE_STAFF_NOT_CONFIRMED");
   for(var member:day.members()) {
    if(!java.util.Set.of("TITULAR","APOYO").contains(member.dayRole().name())) throw new IllegalArgumentException("UNSUPPORTED_EFFECTIVE_ROLE");
    var hours=new TreeSet<Integer>();
    for(var segment:member.segments()) {
     int start=segment.startHour(),end=segment.endHour();
     if(start<0||start>23||end<0||end>24||start==end) throw new IllegalArgumentException("INVALID_EFFECTIVE_SHIFT_HOURS");
     int duration=end>start?end-start:24-start+end;
     for(int offset=0;offset<duration;offset++) hours.add((start+offset)%24);
    }
    if(hours.size()!=member.totalHours()) throw new IllegalArgumentException("INCONSISTENT_EFFECTIVE_SHIFT_HOURS");
    result.add(new Coverage(new Assignment(day.date(),member.workerId(),member.workedCode(),member.support()),hours));
   }
  }
  return List.copyOf(result);
 }
}
