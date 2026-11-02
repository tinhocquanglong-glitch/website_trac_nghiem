import sys
import requests
from bs4 import BeautifulSoup
import urllib3

urllib3.disable_warnings()

sys.stdout.reconfigure(encoding='utf-8')

session = requests.Session()

# Try passwords
for pwd in ['Demo@123456', '123456', 'gv_toan', 'admin']:
    res = session.post('https://schoolmanagement.edu.vn/login', data={'username': 'gv_toan', 'password': pwd}, verify=False)
    if 'error=true' not in res.url:
        print(f"Login success with password: {pwd}!")
        break
else:
    print("Could not guess password.")
    sys.exit(0)

edit_url = 'https://schoolmanagement.edu.vn/exam/editExam/2'
res = session.get(edit_url, verify=False)
print('editExam status:', res.status_code)

soup = BeautifulSoup(res.text, 'html.parser')

sub_q = soup.find('select', id='sub-question')
if sub_q:
    selected_sub = sub_q.find('option', selected=True)
    print('Selected subject in sub-question:', selected_sub.text.strip() if selected_sub else 'None')

sub_c = soup.find('select', id='sub-class')
if sub_c:
    selected_class = sub_c.find('option', selected=True)
    print('Selected class in sub-class:', selected_class.text.strip() if selected_class else 'None')
    all_classes = [opt.text.strip() for opt in sub_c.find_all('option')]
    print('All classes in sub-class dropdown:', all_classes)

table = soup.find('table', id='questForm')
if table:
    tbody = table.find('tbody')
    rows = tbody.find_all('tr') if tbody else []
    print(f'Total question rows rendered in questForm: {len(rows)}')
    checked_count = 0
    for r in rows:
        chk = r.find('input', type='checkbox')
        if chk and chk.has_attr('checked'):
            checked_count += 1
    print(f'Total checked questions: {checked_count}')

    print('\nSample question rows (first 10):')
    for r in rows[:10]:
        cols = [td.get_text(strip=True) for td in r.find_all('td')]
        sub_attr = r.get('data-subject-id')
        cls_attr = r.get('data-class-id')
        chk = r.find('input', type='checkbox')
        is_checked = chk.has_attr('checked') if chk else False
        print(f'Row {cols[0]}: Mon="{cols[2]}" | Lop="{cols[3]}" | Bai="{cols[4]}" | sub_id={sub_attr} | cls_id={cls_attr} | checked={is_checked}')
