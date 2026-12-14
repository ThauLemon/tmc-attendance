# Báo cáo BTL M2 (LaTeX)

Bản PDF đã biên dịch: [BTL_KTPM_M2.pdf](BTL_KTPM_M2.pdf).

## Biên dịch

**Overleaf:** tải `report-overleaf.zip` (hoặc nén thư mục `report/`, bỏ `build/`) lên Overleaf bằng New Project → Upload Project,
chọn compiler **pdfLaTeX**, main document `main.tex`.

Các sơ đồ TikZ đã được biên dịch sẵn thành PDF trong `figures/tikz/`, nên tài liệu chính không nạp TikZ và biên dịch nhanh,
vừa giới hạn thời gian của Overleaf bản miễn phí. Muốn sửa một sơ đồ: sửa `figures/tikz/fig-<tên>.tex` rồi biên dịch riêng file đó
(`cd figures/tikz && pdflatex fig-<tên>.tex`; trên Overleaf có thể chọn file đó làm main document tạm thời) để tạo lại PDF.

**Máy cá nhân** (TeX Live / MiKTeX, cần các gói `vntex`, `babel-vietnamese`, `pgf-umlsd`, `xurl`):

```bash
cd report
latexmk -pdf main.tex      # hoặc chạy pdflatex main.tex hai lần
```

## Cấu trúc

| File | Nội dung |
|---|---|
| `main.tex` | Preamble, header/footer, kiểu TikZ dùng chung |
| `chapters/00-bia.tex` | Trang bìa |
| `chapters/01-gioi-thieu.tex` | Bối cảnh, phạm vi, actor, FR (thêm FR-15..17), use case UC-06 (sửa), UC-16 (mới), NFR |
| `chapters/02-dac-tinh.tex` | Đặc tính kiến trúc, trade-off, fitness function |
| `chapters/03-cau-truc.tex` | Chấm lại kiểu kiến trúc, kiến trúc logic (C&C, sequence), kiến trúc vật lý, truy vết NFR |
| `chapters/04-issues.tex` | Hai Issue: điểm đứt, threat model, cách tích hợp vào kiến trúc |
| `chapters/05-views.tex` | Module view, C&C, allocation (deployment, implementation, work assignment), data view |
| `chapters/06-adr.tex` | ADR-01..10, quy tắc kiến trúc |
| `chapters/07-nguyen-tac-solid.tex` | Nguyên tắc thiết kế, SOLID trỏ vào code thật |
| `chapters/08-cai-dat.tex` | Task 2: phạm vi cài đặt, công nghệ, phần đã cài và chỉ thiết kế |
| `chapters/09-kiem-thu.tex` | Unit test, load test, kiểm thử bảo mật QR, kịch bản docker |
| `chapters/10-reflection.tex` | Reflection |
| `chapters/11-ket-luan.tex` | Kết luận, phân công, tài liệu tham khảo |
| `figures/` | Logo trường và hình dùng lại từ báo cáo M1 |
| `figures/tikz/` | Nguồn TikZ của 8 sơ đồ (`fig-*.tex`, preamble chung `tikz-preamble.tex`) và PDF đã biên dịch |

## Trước khi nộp

Tìm chữ **[Nhóm điền: ...]** (in màu đỏ trong PDF) và điền:

- Kết quả các kịch bản chạy trên docker-compose (Mục 9.4, Bảng 9.x) và p95 trên hệ thống đầy đủ.
- Cột "Hoàn thành" trong bảng phân công. Nhóm tự thống nhất cách ghi nhận phần việc thực tế của từng người.
- Nên đọc lại Reflection (Mục 10) và chỉnh bằng lời của nhóm.
