import sys
import paramiko
import re

sys.stdout.reconfigure(encoding='utf-8')

client = paramiko.SSHClient()
client.set_missing_host_key_policy(paramiko.AutoAddPolicy())
client.connect('103.57.221.164', port=24700, username='root', password='k8!-ekkp5+hWOqTR+xfv', timeout=15)

cmd_get = "curl -s -b /tmp/admin_cookie.txt http://127.0.0.1:8095/exam/editExam/2"
stdin, stdout, stderr = client.exec_command(cmd_get)
html = stdout.read().decode('utf-8', errors='ignore')

# Inspect questions 55 to 65
for qid in range(55, 65):
    m = re.search(r'<tr[^>]*data-ques-id="' + str(qid) + r'"[^>]*>([\s\S]*?)</tr>', html)
    if m:
        inner = m.group(1)
        tds = re.findall(r'<td[^>]*>([\s\S]*?)</td>', inner)
        clean_tds = [re.sub(r'<[^>]+>', '', td).strip() for td in tds]
        print(f"Ques ID {qid}: Mon='{clean_tds[2]}' | Lop='{clean_tds[3]}' | Bai='{clean_tds[4]}' | Checked={'checked' in inner}")
    else:
        print(f"Ques ID {qid}: NOT FOUND")

# Also check #sub-question and #sub-class selected values
m_sub = re.search(r'<select id="sub-question"[^>]*>([\s\S]*?)</select>', html)
if m_sub:
    selected = re.findall(r'<option[^>]*selected[^>]*>([\s\S]*?)</option>', m_sub.group(1))
    print("Selected in #sub-question:", selected)

m_cls = re.search(r'<select id="sub-class"[^>]*>([\s\S]*?)</select>', html)
if m_cls:
    selected = re.findall(r'<option[^>]*selected[^>]*>([\s\S]*?)</option>', m_cls.group(1))
    print("Selected in #sub-class:", selected)
    options = re.findall(r'<option[^>]*>([\s\S]*?)</option>', m_cls.group(1))
    print("Options in #sub-class:", [o.strip() for o in options])

client.close()
