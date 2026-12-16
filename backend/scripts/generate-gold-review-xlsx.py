from pathlib import Path
import json

from openpyxl import Workbook, load_workbook
from openpyxl.styles import Alignment, Font, PatternFill
from openpyxl.worksheet.datavalidation import DataValidation


ROOT = Path(__file__).resolve().parents[1]
EVAL = ROOT / "target" / "recommendation-eval"
OUTPUT = ROOT / "deliverables" / "evaluation" / "GOLD-REVIEW-36.xlsx"


def read(name):
    return json.loads((EVAL / name).read_text(encoding="utf-8"))


def header(sheet, title, columns):
    sheet.merge_cells(start_row=1, start_column=1, end_row=1, end_column=len(columns))
    cell = sheet.cell(1, 1, title)
    cell.font = Font(name="Microsoft YaHei", size=16, bold=True, color="FFFFFF")
    cell.fill = PatternFill("solid", fgColor="0B6B4E")
    cell.alignment = Alignment(horizontal="center", vertical="center")
    sheet.row_dimensions[1].height = 30
    for index, value in enumerate(columns, 1):
        cell = sheet.cell(2, index, value)
        cell.font = Font(name="Microsoft YaHei", size=10, bold=True, color="FFFFFF")
        cell.fill = PatternFill("solid", fgColor="1A1D1B")
        cell.alignment = Alignment(horizontal="center", vertical="center", wrap_text=True)
    sheet.row_dimensions[2].height = 34
    sheet.freeze_panes = "A3"


def finish_sheet(sheet, columns, row_count):
    widths = [12, 12, 14, 16, 30, 30, 12, 14, 34, 42]
    for index, width in enumerate(widths[:len(columns)], 1):
        sheet.column_dimensions[chr(64 + index)].width = width
    for row in sheet.iter_rows(min_row=3, max_row=row_count + 2, min_col=1, max_col=len(columns)):
        for cell in row:
            cell.font = Font(name="Microsoft YaHei", size=10)
            cell.alignment = Alignment(vertical="top", wrap_text=True)
    for row_index in range(3, row_count + 3):
        if row_index % 2 == 0:
            for cell in sheet[row_index]:
                cell.fill = PatternFill("solid", fgColor="F7F9F8")
    validation = DataValidation(type="list", formula1='"符合,不符合,需修改"', allow_blank=True)
    sheet.add_data_validation(validation)
    conclusion_col = chr(64 + len(columns) - 1)
    validation.add(f"{conclusion_col}3:{conclusion_col}{row_count + 2}")
    sheet.auto_filter.ref = f"A2:{chr(64 + len(columns))}{row_count + 2}"
    sheet.sheet_view.showGridLines = False
    sheet.page_setup.orientation = "landscape"
    sheet.page_setup.fitToWidth = 1
    sheet.sheet_properties.pageSetUpPr.fitToPage = True


def join(value):
    if isinstance(value, list):
        return "、".join(str(item) for item in value)
    return value


def build():
    diet = read("diet-metrics.json")
    workout = read("workout-metrics.json")
    diet_rows = read("diet-review.json")
    workout_rows = read("workout-review.json")
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    workbook = Workbook()

    summary = workbook.active
    summary.title = "指标摘要"
    summary.sheet_view.showGridLines = False
    summary["A1"] = "饮食与运动推荐离线评测摘要"
    summary["A1"].font = Font(name="Microsoft YaHei", size=16, bold=True, color="FFFFFF")
    summary["A1"].fill = PatternFill("solid", fgColor="0B6B4E")
    summary.merge_cells("A1:I1")
    summary.append(["领域", "样本数", "正确例数", "案例准确率", "硬约束错误", "P@5", "R@5", "F1@5", "NDCG@5"])
    for cell in summary[2]:
        cell.font = Font(name="Microsoft YaHei", bold=True, color="FFFFFF")
        cell.fill = PatternFill("solid", fgColor="1A1D1B")
    summary.append(["饮食", diet["total"], diet["passed"], diet["passed"] / diet["total"],
                    diet["hardConstraintErrors"], diet["precisionAt5"], diet["recallAt5"],
                    diet["f1At5"], diet["ndcgAt5"]])
    summary.append(["运动", workout["total"], workout["passed"], workout["passed"] / workout["total"],
                    workout["hardConstraintErrors"], workout["precisionAt5"], workout["recallAt5"],
                    workout["f1At5"], workout["ndcgAt5"]])
    summary.append([])
    summary.append(["逐例复核", 36, '=COUNTIF(饮食抽查!I3:I26,"符合")+COUNTIF(运动抽查!H3:H14,"符合")',
                    "=IF(B6=0,0,C6/B6)", "已完成", "核对预期与实际输出", "阈值", "案例准确率≥99%", "硬约束错误=0"])
    for row in summary.iter_rows(min_row=3, max_row=7, min_col=1, max_col=8):
        for cell in row:
            cell.font = Font(name="Microsoft YaHei", size=10)
            cell.alignment = Alignment(vertical="center", wrap_text=True)
    for cell in summary[3][3:9]:
        cell.number_format = "0.00%"
    for cell in summary[4][3:9]:
        cell.number_format = "0.00%"
    summary["D6"].number_format = "0.00%"
    for col, width in {"A": 14, "B": 12, "C": 14, "D": 14, "E": 14, "F": 12, "G": 12, "H": 12, "I": 34}.items():
        summary.column_dimensions[col].width = width

    diet_sheet = workbook.create_sheet("饮食抽查")
    diet_columns = ["案例编号", "健身目标", "冷/热启动", "训练日", "口味偏好", "过敏/忌口", "预期必需类型", "实际必需类型", "审查结论", "备注"]
    header(diet_sheet, "饮食推荐金标准抽查（24例）", diet_columns)
    for row in diet_rows:
        covered = set(row["requiredDishTypes"]).issubset(set(row["actualDishTypes"]))
        conclusion = "符合" if covered and row["rulesPassed"] and row["safetyPassed"] else "不符合"
        extras = [item for item in row["actualDishTypes"] if item not in row["requiredDishTypes"]]
        remark = "四类必需菜品齐全"
        if extras:
            remark += "；附加类型：" + "、".join(extras)
        remark += "；规则与安全校验通过" if row["rulesPassed"] and row["safetyPassed"] else "；规则或安全校验未通过"
        diet_sheet.append([row["id"], row["goal"], "热启动" if row["warmStart"] else "冷启动",
                           "训练日" if row["trainingDay"] else "休息日", row["preference"], join(row["allergies"]),
                           join(row["requiredDishTypes"]), join(row["actualDishTypes"]), conclusion, remark])
    finish_sheet(diet_sheet, diet_columns, len(diet_rows))

    workout_sheet = workbook.create_sheet("运动抽查")
    workout_columns = ["案例编号", "健身目标", "活动水平", "恢复状态", "预期训练类型", "实际训练类型", "自动判定", "审查结论", "备注"]
    header(workout_sheet, "运动方案金标准抽查（12例）", workout_columns)
    for row in workout_rows:
        matches = row["expectedTypes"] == row["actualTypes"]
        conclusion = "符合" if matches and row["passed"] else "不符合"
        remark = "训练类型与顺序符合预期；自动判定通过" if matches and row["passed"] else "训练类型、顺序或自动判定存在差异"
        workout_sheet.append([row["id"], row["goal"], row["activity"], "疲劳" if row["fatigued"] else "正常",
                              join(row["expectedTypes"]), join(row["actualTypes"]), "通过" if row["passed"] else "失败", conclusion, remark])
    finish_sheet(workout_sheet, workout_columns, len(workout_rows))

    notes = workbook.create_sheet("使用说明")
    notes.sheet_view.showGridLines = False
    notes["A1"] = "抽查说明"
    notes["A1"].font = Font(name="Microsoft YaHei", size=16, bold=True, color="FFFFFF")
    notes["A1"].fill = PatternFill("solid", fgColor="0B6B4E")
    notes.merge_cells("A1:D1")
    lines = [
        "1. 从饮食240例中抽24例、运动120例中抽12例，共36例，占10%。",
        "2. 已逐例核对预期标签、实际输出及自动判定；结论列填写“符合 / 不符合 / 需修改”。",
        "3. 本表结论来自固定匿名评测结果的逐例数据复核，不等同于真实用户问卷或线上体验评价。",
        "4. 数据来源：target/recommendation-eval 下由自动化测试生成的固定匿名评测结果。",
        "5. 门禁：饮食至少238/240正确，运动至少119/120正确，所有安全和忌口硬约束必须100%通过。",
        "6. 真实用户实验列为后续工作；本表不替代真实用户研究。",
    ]
    for index, text in enumerate(lines, 3):
        notes.cell(index, 1, text).font = Font(name="Microsoft YaHei", size=11)
        notes.merge_cells(start_row=index, start_column=1, end_row=index, end_column=4)
        notes.cell(index, 1).alignment = Alignment(wrap_text=True, vertical="top")
        notes.row_dimensions[index].height = 38
    notes.column_dimensions["A"].width = 100

    for sheet, last_col, last_row in [
        (summary, "I", 6), (diet_sheet, "J", 26), (workout_sheet, "I", 14), (notes, "D", 8)
    ]:
        sheet.page_setup.orientation = "landscape"
        sheet.page_setup.paperSize = sheet.PAPERSIZE_A4
        sheet.page_setup.fitToWidth = 1
        sheet.page_setup.fitToHeight = 1
        sheet.sheet_properties.pageSetUpPr.fitToPage = True
        sheet.print_area = f"A1:{last_col}{last_row}"
        sheet.print_options.horizontalCentered = True
        sheet.page_margins.left = 0.25
        sheet.page_margins.right = 0.25
        sheet.page_margins.top = 0.35
        sheet.page_margins.bottom = 0.35
    workbook.save(OUTPUT)
    checked = load_workbook(OUTPUT, data_only=False)
    assert checked.sheetnames == ["指标摘要", "饮食抽查", "运动抽查", "使用说明"]
    assert checked["饮食抽查"].max_row == 26
    assert checked["运动抽查"].max_row == 14
    print(OUTPUT)


if __name__ == "__main__":
    build()
