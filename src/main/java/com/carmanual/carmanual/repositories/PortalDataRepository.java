package com.carmanual.carmanual.repositories;

import com.carmanual.carmanual.models.PortalData;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PortalDataRepository extends JpaRepository<PortalData, Long> {
    List<PortalData> findByResourceTypeOrderByIdAsc(String resourceType);

    List<PortalData> findByResourceTypeAndOwnerIdOrderByIdAsc(String resourceType, Long ownerId);

    List<PortalData> findByResourceTypeAndRecordKey(String resourceType, String recordKey);

    Optional<PortalData> findByResourceTypeAndOwnerIdAndRecordKey(
            String resourceType, Long ownerId, String recordKey);

    void deleteByResourceTypeAndOwnerIdAndRecordKeyNotIn(
            String resourceType, Long ownerId, List<String> recordKeys);

    void deleteByResourceTypeAndOwnerId(String resourceType, Long ownerId);
}
