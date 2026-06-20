package com.example.enterprisedocumentstorageandsharingplatform.repository;

import com.example.enterprisedocumentstorageandsharingplatform.entity.Share;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ShareRepository extends JpaRepository<Share, Integer> {

    Optional<Share> findByShareToken(String shareToken);

    List<Share> findByCreatedBy(Integer userId);

    List<Share> findByResourceTypeAndResourceId(Share.ResourceType resourceType, Integer resourceId);

    @Modifying
    @Query("update Share s set s.isActive = false where s.id = :id")
    int deactivate(@Param("id") Integer id);

    @Query("select s from Share s where s.isActive = true and (s.expireTime is null or s.expireTime > current_timestamp)")
    List<Share> findAllActive();

    @Query("select s from Share s order by s.createdAt desc")
    List<Share> findAllOrderByCreatedAtDesc();

    @Query("select s from Share s where s.createdBy = :userId order by s.createdAt desc")
    List<Share> findByCreatedByOrderByCreatedAtDesc(@Param("userId") Integer userId);

    @Query("select s from Share s where s.resourceType = :type order by s.createdAt desc")
    List<Share> findByResourceTypeOrderByCreatedAtDesc(@Param("type") Share.ResourceType type);

    @Query("select s from Share s where s.isActive = :isActive order by s.createdAt desc")
    List<Share> findByIsActiveOrderByCreatedAtDesc(@Param("isActive") Boolean isActive);

    // 按目标查询（用于部门或指定用户的分享）
    @Query("select s from Share s where s.isActive = true and (s.targetType = 'all' or (s.targetType = :targetType and s.targetId = :targetId)) order by s.createdAt desc")
    List<Share> findAccessibleShares(@Param("targetType") Share.TargetType targetType, @Param("targetId") Integer targetId);
}
