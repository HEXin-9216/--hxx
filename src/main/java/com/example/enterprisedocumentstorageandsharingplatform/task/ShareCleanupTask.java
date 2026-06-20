package com.example.enterprisedocumentstorageandsharingplatform.task;

import com.example.enterprisedocumentstorageandsharingplatform.service.ShareService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 定时任务：自动清理过期的分享链接
 *
 * 每小时执行一次，将所有已过期的分享链接标记为失效
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ShareCleanupTask {

    private final ShareService shareService;

    /**
     * 每小时执行一次：清理过期分享
     * 使用cron表达式：0 0 * * * ? = 每小时第0分钟第0秒执行
     */
    @Scheduled(cron = "0 0 * * * ?")
    public void cleanupExpiredShares() {
        log.info("[定时任务] 开始清理过期分享，当前时间: {}", LocalDateTime.now());
        try {
            shareService.deactivateExpiredShares();
            log.info("[定时任务] 过期分享清理完成");
        } catch (Exception e) {
            log.error("[定时任务] 清理过期分享失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 每天凌晨3点执行一次完整清理（包括日志归档等）
     * 使用cron表达式：0 0 3 * * ? = 每天凌晨3点执行
     */
    @Scheduled(cron = "0 0 3 * * ?")
    public void dailyCleanup() {
        log.info("[定时任务] 开始每日清理，当前时间: {}", LocalDateTime.now());
        try {
            // 1. 清理过期分享
            shareService.deactivateExpiredShares();

            // 2. 可以添加其他每日清理任务，如：
            // - 清理过期的上传审批记录（如7天前的已拒绝记录）
            // - 归档旧的日志记录
            // - 清理临时文件

            log.info("[定时任务] 每日清理完成");
        } catch (Exception e) {
            log.error("[定时任务] 每日清理失败: {}", e.getMessage(), e);
        }
    }
}
