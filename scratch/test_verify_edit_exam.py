import sys
import paramiko

sys.stdout.reconfigure(encoding='utf-8')

client = paramiko.SSHClient()
client.set_missing_host_key_policy(paramiko.AutoAddPolicy())
client.connect('103.57.221.164', port=24700, username='root', password='k8!-ekkp5+hWOqTR+xfv', timeout=15)

test_script = """
import requests
from bs4 import BeautifulSoup

session = requests.Session()
# 1. Login as gv_toan
login_url = 'http://127.0.0.1:8095/login'
res = session.post(login_url, data={'username': 'gv_toan', 'password': '123'})
print('Login status:', res.status_code)

# 2. Get /exam/editExam/2
edit_url = 'http://127.0.0.1:8095/exam/editExam/2'
res = session.get(edit_url)
print('editExam status:', res.status_code)

soup = BeautifulSoup(res.text, 'html.parser')

# Check #sub-question options
sub_q = soup.find('select', id='sub-question')
if sub_q:
    selected_sub = sub_q.find('option', selected=True)
    print('Selected subject in sub-question:', selected_sub.text if selected_sub else 'None')

# Check #sub-class options
sub_c = soup.find('select', id='sub-class')
if sub_c:
    selected_class = sub_c.find('option', selected=True)
    print('Selected class in sub-class:', selected_class.text if selected_class else 'None')
    all_classes = [opt.text.strip() for opt in sub_c.find_all('option')]
    print('All classes in sub-class dropdown:', all_classes)

# Check questions table #questForm
table = soup.find('table', id='questForm')
if table:
    tbody = table.find('tbody')
    rows = tbody.find_all('tr') if tbody else []
    print(f'Total question rows rendered in questForm: {len(rows)}')
    
    # Check first 5 rows
    for r in rows[:5]:
        cols = [td.get_text(strip=True) for td in r.find_all('td')]
        sub_attr = r.get('data-subject-id')
        cls_attr = r.get('data-class-id')
        chk = r.find('input', type='checkbox')
        is_checked = chk.has_attr('checked') if chk else False
        print(f'Row: STT={cols[0]} | Title={cols[1][:30]}... | Mon={cols[2]} | Lop={cols[3]} | sub_id={sub_attr} | cls_id={cls_attr} | checked={is_checked}')
"""

stdin, stdout, stderr = client.exec_command(f"python3 -c \"{test_script}\"")
print(stdout.read().decode('utf-8', errors='ignore'))
err = stderr.read().decode('utf-8', errors='ignore')
if err:
    print('ERR:', err)

client.close()
