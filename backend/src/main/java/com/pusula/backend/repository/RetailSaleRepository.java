package com.pusula.backend.repository;
import com.pusula.backend.entity.RetailSale;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface RetailSaleRepository extends JpaRepository<RetailSale,Long> {
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths="lines")
    List<RetailSale> findByCompanyIdAndCustomerIdAndInstallationTicketId(Long company, Long customer, Long ticket);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select s from RetailSale s where s.id=:id and s.companyId=:company")
    Optional<RetailSale> forClaim(@org.springframework.data.repository.query.Param("id") Long id,@org.springframework.data.repository.query.Param("company") Long company);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths="lines")
    List<RetailSale> findByCompanyIdAndSellerIdAndCustomerIdOrderByIdDesc(Long company,Long seller,Long customer);
    Optional<RetailSale> findByCompanyIdAndRequestKey(Long company,UUID key);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths="lines")
    List<RetailSale> findByCompanyIdAndCustomerIdOrderByIdDesc(Long company,Long customer);
}
