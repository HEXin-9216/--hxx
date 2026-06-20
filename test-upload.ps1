# 企业文档平台测试脚本
Write-Host "====================================" -ForegroundColor Cyan
Write-Host "企业文档存储与分享平台 - 测试脚本" -ForegroundColor Cyan
Write-Host "====================================" -ForegroundColor Cyan
Write-Host ""
Write-Host "1. 检查应用状态..." -ForegroundColor Yellow
$response = Invoke-WebRequest -Uri "http://localhost:8080/login" -UseBasicParsing -TimeoutSec 5 -ErrorAction SilentlyContinue
if ($response.StatusCode -eq 200) {
    Write-Host "   [OK] 应用运行正常 (状态码: $($response.StatusCode))" -ForegroundColor Green
} else {
    Write-Host "   [ERROR] 应用未响应，请检查是否已启动" -ForegroundColor Red
}
Write-Host ""
Write-Host "2. 测试登录页面访问..." -ForegroundColor Yellow
Write-Host "   请在浏览器中打开: http://localhost:8080/login" -ForegroundColor Cyan
Write-Host ""
Write-Host "3. 测试 API 端点..." -ForegroundColor Yellow
Write-Host ""
Write-Host "====================================" -ForegroundColor Cyan
Write-Host "测试步骤:" -ForegroundColor Green
Write-Host ""
Write-Host "1. 打开浏览器访问 http://localhost:8080/login" -ForegroundColor White
Write-Host "2. 使用员工账号登录（用户名: employee1, 密码: password123）" -ForegroundColor White
Write-Host "3. 点击左侧菜单'我的文件'" -ForegroundColor White
Write-Host "4. 在左侧选择部门文件夹" -ForegroundColor White
Write-Host "5. 点击右上角的'上传'按钮" -ForegroundColor White
Write-Host "6. 选择要上传的文件进行测试" -ForegroundColor White
Write-Host ""
Write-Host "====================================" -ForegroundColor Cyan
Write-Host "如果上传遇到问题，请查看浏览器控制台(F12)获取详细错误信息" -ForegroundColor Yellow
Write-Host ""
