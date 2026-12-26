-- Dữ liệu giả lập. id bác sĩ trùng tài khoản bacsi01, bacsi02 do identity-service tạo (DemoAccounts).
insert into specialties (id, code, name) values
    ('00000000-0000-4000-8000-000000000101', 'NOI_TONG_QUAT', 'Nội tổng quát'),
    ('00000000-0000-4000-8000-000000000102', 'NHI', 'Nhi khoa'),
    ('00000000-0000-4000-8000-000000000103', 'DA_LIEU', 'Da liễu');

insert into doctors (id, specialty_id, full_name, description) values
    ('00000000-0000-4000-8000-000000000021', '00000000-0000-4000-8000-000000000101', 'Bác sĩ Demo 01', 'Khám nội tổng quát, theo dõi bệnh mạn tính.'),
    ('00000000-0000-4000-8000-000000000022', '00000000-0000-4000-8000-000000000102', 'Bác sĩ Demo 02', 'Khám và tư vấn sức khỏe cho trẻ em.');
