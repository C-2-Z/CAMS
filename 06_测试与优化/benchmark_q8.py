"""Compare Q8 plans on a disposable MySQL database using the mysql client."""

import argparse
import hashlib
from pathlib import Path
import re
import statistics
import subprocess
import uuid


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--mysql", default="mysql", help="Path to mysql or mysql.exe")
    parser.add_argument("--defaults-file", help="MySQL client option file outside the repository")
    parser.add_argument("--port", type=int, required=True, help="Port of the local test server")
    parser.add_argument("--user", default="root", help="Account on the local test server")
    args = parser.parse_args()

    command = [args.mysql]
    if args.defaults_file:
        command.append(f"--defaults-file={args.defaults_file}")
    else:
        command.append("--no-defaults")
    command.extend([
        "--no-login-paths", "--protocol=TCP", "--host=127.0.0.1", f"--port={args.port}",
        f"--user={args.user}", "--default-character-set=utf8mb4", "--batch", "--raw",
        "--skip-column-names", "--connect-timeout=5",
    ])

    task_dir = Path(__file__).resolve().parent
    source_dir = task_dir.parent / "04_数据库实现"
    schema = "cams_task6_" + uuid.uuid4().hex

    def sql(statement):
        result = subprocess.run(
            command, input=statement.encode("utf-8"),
            capture_output=True, check=False, timeout=120,
        )
        if result.returncode:
            raise RuntimeError(result.stderr.decode("utf-8", errors="replace").strip())
        return result.stdout.decode("utf-8").strip()

    create = (source_dir / "create_tables.sql").read_text(encoding="utf-8-sig")
    seed = (source_dir / "insert_data.sql").read_text(encoding="utf-8-sig")
    fixture = (task_dir / "性能测试数据.sql").read_text(encoding="utf-8-sig")
    queries = (source_dir / "query.sql").read_text(encoding="utf-8-sig")
    q8 = queries.split("-- Q8 ", 1)[1].split("\n", 1)[1].strip()
    create = re.sub(r"^(?:CREATE DATABASE[^;]*|USE cams);$", "", create, flags=re.MULTILINE)
    seed = re.sub(r"^USE cams;\s*$", "", seed, flags=re.MULTILINE)

    print("MySQL version:", sql("SELECT VERSION();"))
    sql(f"CREATE DATABASE {schema} CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;")
    try:
        use = f"USE {schema};\n"
        sql(use + create + "\n" + seed)
        sample = sql(use + q8)
        sql(use + fixture)
        sql(use + "CREATE INDEX ix_task6_enrollment_class_score ON enrollment (class_id, score) INVISIBLE;")
        sql(use + "ANALYZE TABLE teaching_class, enrollment;")
        print("Rows (student, teaching_class, enrollment):", sql(use + """
            SELECT (SELECT COUNT(*) FROM student), (SELECT COUNT(*) FROM teaching_class),
                   (SELECT COUNT(*) FROM enrollment);
        """).replace("\t", ", "))

        def compare_query(visibility, prefix=""):
            switch = "ON" if visibility else "OFF"
            return sql(use + f"SET SESSION optimizer_switch='use_invisible_indexes={switch}';\n"
                       + prefix + q8)

        baseline = compare_query(False)
        optimized = compare_query(True)
        if baseline != optimized:
            raise RuntimeError("Q8 results differ between the two index settings")
        rows = baseline.splitlines()
        original_classes = [row for row in rows if int(row.split("\t", 1)[0]) < 10000]
        if original_classes != sample.splitlines():
            raise RuntimeError("Synthetic data changed the original sample's Q8 rows")
        print(f"Identical ordered results: {len(rows)} rows")
        print("Result SHA-256:", hashlib.sha256(baseline.encode("utf-8")).hexdigest())
        print("Sample (class, course, teacher, capacity, enrolled, seats, graded, mean, pass %):")
        print(sample)

        plans = {}
        times = {False: [], True: []}
        for round_no in range(8):
            order = (False, True) if round_no % 2 == 0 else (True, False)
            for visibility in order:
                plan = compare_query(visibility, "EXPLAIN ANALYZE FORMAT=TREE ")
                root = re.search(r"actual time=[\d.]+\.\.([\d.]+) rows=", plan)
                if root is None:
                    raise RuntimeError(f"Could not read the root timing:\n{plan}")
                if round_no:
                    times[visibility].append(float(root.group(1)))
                    plans[visibility] = plan

        for mode, label in [(False, "Baseline"), (True, "Candidate index enabled")]:
            print(f"\n{label} root times (ms): {times[mode]}")
            print(f"{label} median (ms): {statistics.median(times[mode]):.3f}")
            print(plans[mode])
    finally:
        sql(f"DROP DATABASE {schema};")


if __name__ == "__main__":
    main()
