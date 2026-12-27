-- Log của PostgreSQL, Kafka, nginx là chữ thường: đưa về cùng bộ trường với service để tìm được bằng cùng một câu truy vấn.
function normalize(tag, timestamp, record)
  local service = (record["attrs"] or {})["com.docker.compose.service"]
  record["attrs"], record["stream"] = nil, nil

  local line = record["raw"]
  if line then
    line = line:gsub("%s+$", "")
    record["raw"] = nil
    record["message"] = line
    record["service"] = { name = service }
    -- PostgreSQL ghi "ERROR:", Kafka ghi "] ERROR ["
    local level = "INFO"
    if line:find("FATAL") or line:find("PANIC") or line:find("ERROR") then level = "ERROR"
    elseif line:find("WARN") then level = "WARN" end
    record["log"] = { level = level }
    -- nginx ghi mã truy vết ở cuối dòng, không có thì ghi "-"
    if service == "web" then record["correlationId"] = line:match(" (%w[%w%-]+)$") end
  end
  return 2, timestamp, record      -- 2: đổi nội dung, giữ nguyên giờ
end
