package com.edu.unicauca.gasstation.backend.sales.application;
import com.edu.unicauca.gasstation.backend.inventory.FuelType;
import com.edu.unicauca.gasstation.backend.sales.domain.services.SalesTargetStoragePolicy;
import com.edu.unicauca.gasstation.backend.sales.exception.SalesTargetRevisionConflictException;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service @RequiredArgsConstructor @Transactional(readOnly=true)
public class MonthlyFuelTargetService {
 private final JdbcTemplate jdbc;
 private final com.edu.unicauca.gasstation.backend.sales.domain.services.SalesTargetService configured;
 public record Target(long id,int year,int month,FuelType fuelType,BigDecimal amount,String source,long revision,String actor,Instant createdAt) {
  public String getUnit() { return "GALLONS"; }
 }
 private static YearMonth period(int year,int month) {
  if(year<1||year>9999||month<1||month>12) throw new IllegalArgumentException("Year must be 1..9999"); return YearMonth.of(year,month);
 }
 public List<Target> list(int year,int month) {
  period(year,month);
  return jdbc.query("SELECT DISTINCT ON (fuel_type) * FROM sales_monthly_fuel_target WHERE target_year=? AND target_month=? ORDER BY fuel_type,revision DESC",(row,n)->new Target(row.getLong("id"),year,month,FuelType.valueOf(row.getString("fuel_type")),row.getBigDecimal("amount"),row.getString("source"),row.getLong("revision"),row.getString("actor"),row.getTimestamp("created_at").toInstant()),year,month);
 }
 public record Status(String state,List<Target> targets,BigDecimal completeFuelTotal,BigDecimal configuredAggregate,String unit) { }
 public Status status(int year,int month) {
  var values=list(year,month);
  var aggregate=configured.findByIdentity(new com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetIdentity(com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetPeriod.monthly(year,month),com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetCategory.FUEL_AGGREGATE));
  var sum=values.size()==FuelType.values().length?values.stream().map(Target::amount).reduce(BigDecimal.ZERO,BigDecimal::add):null;
  var total=aggregate.map(row->row.target().value()).orElse(null);
  return new Status(sum==null?"INCOMPLETE_FUEL_TARGETS":total==null?"AGGREGATE_TARGET_NOT_CONFIGURED":sum.compareTo(total)==0?"CONSISTENT":"AGGREGATE_MISMATCH",values,sum,total,"GALLONS");
 }
 public List<Target> history(int year,int month,FuelType fuel) {
  period(year,month); Objects.requireNonNull(fuel);
  return jdbc.query("SELECT * FROM sales_monthly_fuel_target WHERE target_year=? AND target_month=? AND fuel_type=? ORDER BY revision",(row,n)->new Target(row.getLong("id"),year,month,fuel,row.getBigDecimal("amount"),row.getString("source"),row.getLong("revision"),row.getString("actor"),row.getTimestamp("created_at").toInstant()),year,month,fuel.name());
 }
 @Transactional public Target save(int year,int month,FuelType fuel,BigDecimal amount,String source,Long expectedRevision,String actor) {
  period(year,month); Objects.requireNonNull(fuel); Objects.requireNonNull(amount); SalesTargetStoragePolicy.validate(amount);
  if(amount.signum()<0||source==null||source.isBlank()||source.length()>500||actor==null||actor.isBlank()||actor.length()>120||expectedRevision!=null&&expectedRevision<0) throw new IllegalArgumentException("Nonnegative amount, source, actor and valid revision required");
  jdbc.queryForList("SELECT pg_advisory_xact_lock(hashtext(?))","monthly-fuel/"+year+"/"+month+"/"+fuel);
  var previous=list(year,month).stream().filter(row->row.fuelType()==fuel).toList();
  long next=0;
  if(previous.isEmpty()) { if(expectedRevision!=null) throw new SalesTargetRevisionConflictException(); }
  else { var latest=previous.getLast(); if(expectedRevision==null||latest.revision()!=expectedRevision) throw new SalesTargetRevisionConflictException(); next=latest.revision()+1; }
  return jdbc.queryForObject("INSERT INTO sales_monthly_fuel_target(target_year,target_month,fuel_type,amount,source,revision,actor) VALUES (?,?,?,?,?,?,?) RETURNING *",(row,n)->new Target(row.getLong("id"),year,month,fuel,row.getBigDecimal("amount"),row.getString("source"),row.getLong("revision"),row.getString("actor"),row.getTimestamp("created_at").toInstant()),year,month,fuel.name(),amount,source.trim(),next,actor);
 }
}
