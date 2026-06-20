/**
 * Session Idle Timeout - 空闲超时自动退出登录
 *
 * 功能：监控用户操作（鼠标、键盘、点击、滚动、触摸），
 *       3 分钟无操作弹出 10 秒倒计时警告，倒计时结束自动退出。
 */
(function () {
    var IDLE_TIMEOUT = 10 * 60 * 1000;  // 10 分钟（毫秒）
    var WARNING_DURATION = 10;            // 警告倒计时秒数

    var idleTimer = null;
    var warningTimer = null;
    var warningCountdown = WARNING_DURATION;
    var warningInterval = null;
    var isWarningShown = false;
    var modal = null;

    /* ---- 核心函数 ---- */

    function resetIdleTimer() {
        clearTimers();
        if (!isWarningShown) {
            idleTimer = setTimeout(showWarning, IDLE_TIMEOUT);
        }
    }

    function clearTimers() {
        if (idleTimer !== null) {
            clearTimeout(idleTimer);
            idleTimer = null;
        }
        if (warningTimer !== null) {
            clearTimeout(warningTimer);
            warningTimer = null;
        }
        if (warningInterval !== null) {
            clearInterval(warningInterval);
            warningInterval = null;
        }
    }

    function showWarning() {
        isWarningShown = true;
        warningCountdown = WARNING_DURATION;

        // 创建弹窗
        modal = document.createElement('div');
        modal.id = 'idle-timeout-modal';
        modal.innerHTML =
            '<div class="idle-modal-backdrop"></div>' +
            '<div class="idle-modal-content">' +
            '  <div class="idle-modal-icon">' +
            '    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">' +
            '      <circle cx="12" cy="12" r="10"></circle>' +
            '      <polyline points="12 6 12 12 16 14"></polyline>' +
            '    </svg>' +
            '  </div>' +
            '  <h2>会话即将过期</h2>' +
            '  <p>您已超过 3 分钟无操作，为保障账户安全，系统将在</p>' +
            '  <div class="idle-countdown">' +
            '    <span id="idle-countdown-number">' + warningCountdown + '</span>' +
            '    <span class="idle-countdown-unit">秒</span>' +
            '  </div>' +
            '  <p>后自动退出登录</p>' +
            '  <button id="idle-stay-btn">继续使用</button>' +
            '</div>';
        document.body.appendChild(modal);

        // 添加样式
        injectStyles();

        // 绑定"继续使用"按钮
        document.getElementById('idle-stay-btn').addEventListener('click', stayLoggedIn);

        // 倒计时
        warningInterval = setInterval(function () {
            warningCountdown--;
            var numEl = document.getElementById('idle-countdown-number');
            if (numEl) {
                numEl.textContent = warningCountdown;
                // 最后 3 秒高亮警示
                if (warningCountdown <= 3) {
                    numEl.style.color = '#ef4444';
                    numEl.style.transform = 'scale(1.3)';
                }
            }
            if (warningCountdown <= 0) {
                clearInterval(warningInterval);
                performLogout();
            }
        }, 1000);

        // 10 秒兜底强制退出
        warningTimer = setTimeout(performLogout, WARNING_DURATION * 1000);
    }

    function stayLoggedIn() {
        if (modal) {
            modal.parentNode.removeChild(modal);
            modal = null;
        }
        isWarningShown = false;
        warningCountdown = WARNING_DURATION;
        resetIdleTimer();
        // 通知后端刷新 Session（可选）
        pingSession();
    }

    function performLogout() {
        clearTimers();
        isWarningShown = false;
        if (modal) {
            modal.parentNode.removeChild(modal);
            modal = null;
        }
        window.location.href = '/logout';
    }

    function pingSession() {
        // 向后端发送一个请求以刷新 Session 活跃时间
        var xhr = new XMLHttpRequest();
        xhr.open('GET', '/api/me', true);
        xhr.withCredentials = true;
        xhr.send();
    }

    /* ---- 样式注入 ---- */

    function injectStyles() {
        var style = document.createElement('style');
        style.id = 'idle-timeout-styles';
        style.textContent = [
            '#idle-timeout-modal {',
            '  position: fixed;',
            '  top: 0; left: 0; right: 0; bottom: 0;',
            '  z-index: 99999;',
            '  display: flex;',
            '  align-items: center;',
            '  justify-content: center;',
            '}',
            '.idle-modal-backdrop {',
            '  position: absolute;',
            '  top: 0; left: 0; right: 0; bottom: 0;',
            '  background: rgba(0, 0, 0, 0.65);',
            '  backdrop-filter: blur(4px);',
            '}',
            '.idle-modal-content {',
            '  position: relative;',
            '  background: #1a1a24;',
            '  border: 1px solid rgba(99, 102, 241, 0.3);',
            '  border-radius: 16px;',
            '  padding: 40px 48px;',
            '  text-align: center;',
            '  max-width: 420px;',
            '  width: 90%;',
            '  box-shadow: 0 20px 60px rgba(0,0,0,0.5), 0 0 40px rgba(99,102,241,0.15);',
            '  color: #ffffff;',
            '  font-family: "Inter", -apple-system, BlinkMacSystemFont, sans-serif;',
            '}',
            '.idle-modal-icon {',
            '  width: 64px; height: 64px;',
            '  margin: 0 auto 20px;',
            '  background: rgba(99, 102, 241, 0.15);',
            '  border-radius: 50%;',
            '  display: flex;',
            '  align-items: center;',
            '  justify-content: center;',
            '}',
            '.idle-modal-icon svg {',
            '  width: 32px; height: 32px;',
            '  color: #6366f1;',
            '}',
            '.idle-modal-content h2 {',
            '  font-size: 20px;',
            '  font-weight: 600;',
            '  margin-bottom: 12px;',
            '  color: #ffffff;',
            '}',
            '.idle-modal-content p {',
            '  font-size: 14px;',
            '  color: rgba(255,255,255,0.6);',
            '  margin-bottom: 8px;',
            '  line-height: 1.5;',
            '}',
            '.idle-countdown {',
            '  display: flex;',
            '  align-items: baseline;',
            '  justify-content: center;',
            '  gap: 4px;',
            '  margin: 16px 0;',
            '}',
            '#idle-countdown-number {',
            '  font-size: 64px;',
            '  font-weight: 700;',
            '  color: #6366f1;',
            '  line-height: 1;',
            '  transition: transform 0.2s, color 0.2s;',
            '}',
            '.idle-countdown-unit {',
            '  font-size: 18px;',
            '  color: rgba(255,255,255,0.5);',
            '}',
            '#idle-stay-btn {',
            '  margin-top: 20px;',
            '  padding: 12px 36px;',
            '  background: #6366f1;',
            '  color: #ffffff;',
            '  border: none;',
            '  border-radius: 10px;',
            '  font-size: 15px;',
            '  font-weight: 500;',
            '  cursor: pointer;',
            '  transition: background 0.2s, transform 0.1s;',
            '  font-family: inherit;',
            '}',
            '#idle-stay-btn:hover {',
            '  background: #818cf8;',
            '}',
            '#idle-stay-btn:active {',
            '  transform: scale(0.97);',
            '}'
        ].join('\n');
        document.head.appendChild(style);
    }

    /* ---- 事件绑定 ---- */

    var events = ['mousemove', 'mousedown', 'keydown', 'scroll', 'touchstart', 'click'];
    for (var i = 0; i < events.length; i++) {
        document.addEventListener(events[i], resetIdleTimer, { passive: true });
    }

    /* ---- 启动 ---- */

    resetIdleTimer();

})();
