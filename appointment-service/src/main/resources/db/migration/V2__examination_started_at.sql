-- Có giá trị = bác sĩ đã bắt đầu ghi kết quả khám. Từ lúc đó lịch chỉ còn đi tới COMPLETED, kể cả khi event báo khám xong tới muộn.
alter table appointments add column examination_started_at timestamptz;
