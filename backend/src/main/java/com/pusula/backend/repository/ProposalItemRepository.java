package com.pusula.backend.repository;

import com.pusula.backend.entity.ProposalItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProposalItemRepository extends JpaRepository<ProposalItem, Long> {
    @org.springframework.data.jpa.repository.Query(
            "select i.description from ProposalItem i where i.companyId=:company and"
                + " i.lineKind='LABOR' and i.proposal.isDeleted=false group by i.description order"
                + " by max(i.id) desc")
    java.util.List<String> recentServices(
            @org.springframework.data.repository.query.Param("company") Long company,
            org.springframework.data.domain.Pageable page);
}
