import re

src = r'd:\2025-2026-2\EDocStoandSha\EnterpriseDocumentStorageAndSharingPlatform\src\main\resources\templates\employee\files.html'
with open(src, encoding='utf-8') as f:
    content = f.read()

# Find the script tag boundaries
script_start = content.find('<script>') + 9
script_end = content.find('</script>')

# Only escape ${...} inside the script tag
before_script = content[:script_start]
script = content[script_start:script_end]
after_script = content[script_end:]

# Escape ${...} as \${...} inside JS to prevent Thymeleaf processing
# But we need to be careful: only escape inside template literals
# A safer approach: replace ${ with \${ everywhere in the script
# (backslash in Thymeleaf text mode means literal backslash, so \${ stays as \${)
fixed_script = script.replace('${', r'\${')

# Write back
with open(src, 'w', encoding='utf-8') as f:
    f.write(before_script + fixed_script + after_script)

print('Fixed! Escaped ${ inside <script> block')
print('Script length before:', len(script))
print('Script length after:', len(fixed_script))
