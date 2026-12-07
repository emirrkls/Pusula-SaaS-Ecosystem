package com.pusula.backend.repository;
import com.pusula.backend.entity.CustomerEquipment;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.*;
public interface CustomerEquipmentRepository extends JpaRepository<CustomerEquipment,Long>{
    @Lock(LockModeType.PESSIMISTIC_WRITE) Optional<CustomerEquipment> findByCompanyIdAndId(Long company,Long id);
    List<CustomerEquipment> findByCompanyIdAndCustomerIdOrderByLabel(Long company,Long customer);
    boolean existsByCompanyIdAndCustomerIdAndLabelKey(Long company,Long customer,String key);
    @Query("select e,c.name,c.phone from CustomerEquipment e, Customer c where c.id=e.customerId and c.companyId=e.companyId and e.companyId=:company and e.dueDate is not null order by e.dueDate,e.id")
    List<Object[]> office(@Param("company") Long company);
    @Query("select e.companyId,e.id from CustomerEquipment e,Customer c where c.id=e.customerId and c.companyId=e.companyId and e.notifyOn<=:day and e.notifiedOn is null and e.bookedTicketId is null order by e.notifyOn,e.id")
    List<Object[]> due(@Param("day") LocalDate day,Pageable limit);
}
