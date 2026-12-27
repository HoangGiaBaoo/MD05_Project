-- Giá giả lập. CONSULTATION bắt buộc phải có: hóa đơn nào cũng có một dòng tiền khám.
insert into service_prices (code, name, unit_price, version) values
    ('CONSULTATION', 'Khám bệnh', 150000, 0),
    ('BLOOD_TEST', 'Xét nghiệm máu', 80000, 0),
    ('XRAY', 'Chụp X-quang', 120000, 0);
