"""Одно обращение к алгоритмам LMS по UTF-8 JSON через stdin и stdout."""

import json
import sys

from lms.analytics import build_course_report
from lms.curriculum import build_module_order
from lms.enrollment import check_enrollment
from lms.grading import grade_attempt
from lms.progress import evaluate_progress, make_certificate_number


def dispatch(operation, arguments):
    if operation == "A1":
        order, errors = build_module_order(**arguments)
        return {"order": order, "errors": errors}
    if operation == "A2":
        allowed, reason = check_enrollment(**arguments)
        return {"allowed": allowed, "reason": reason}
    if operation == "A3":
        arguments["selected"] = {
            int(question): set(options)
            for question, options in arguments["selected"].items()
        }
        return grade_attempt(**arguments)
    if operation == "A4":
        certificate = arguments.pop("certificate")
        arguments["modules"] = {
            int(module): row for module, row in arguments["modules"].items()
        }
        arguments["viewed_lessons"] = set(arguments["viewed_lessons"])
        result = evaluate_progress(**arguments)
        if result["status"] == "completed":
            result["certificate_number"] = make_certificate_number(**certificate)
        return result
    if operation == "A5":
        return build_course_report(**arguments)
    raise ValueError(f"Неизвестная операция: {operation}")


def main():
    try:
        request = json.loads(sys.stdin.buffer.read().decode("utf-8"))
        response = {"result": dispatch(request["operation"], request["arguments"])}
        output = json.dumps(response, ensure_ascii=False, allow_nan=False)
    except (ValueError, KeyError, AttributeError, TypeError) as error:
        output = json.dumps({"error": str(error)}, ensure_ascii=False)
    sys.stdout.buffer.write((output + "\n").encode("utf-8"))


if __name__ == "__main__":
    main()
