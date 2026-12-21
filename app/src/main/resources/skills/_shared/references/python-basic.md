# Python interview focus (Language core + simultaneous release + engineering practice)

## Data models and syntax properties
- All objects:`id()`/`type()`/`value`, variable object(s)vs variable object(s) (int/str/tuple).
- Magic method:`__init__` vs `__new__`, `__str__` vs `__repr__`, `__eq__` vs `__hash__`, `__enter__`/`__exit__`(Confidental Manager).
- Multiple Inheritance and MRO: C3 linear algorithms,`super()` Call along the MRO chain.
- Descriptor protocol:`__get__`/`__set__`/`__delete__`, lower level of production/classmethod/staticmethod is achieved.

## Interrogate, generator and decorator
- Interrogate protocol:`__iter__` + `__next__`, `StopIteration` Quit,`for` (c) The bottom of the cycle.
- Generator:`yield` Suspend and restore, inertia for value, memory advantage (process large datasets/infinite sequences).
- Generator expression vs list debut: the balance of memory vs speed.
- Decorator: Closed package + `@` Syntax: Sugar, Parameter Decorator (three layers of mosaic),`functools.wraps` Keep meta-information.
- Class decorations vs function decorations,`__call__` Achieved.

## GIL with co-match model
- GIL (global interpreter lock): Cdython's memory security mechanism, CPU-intensive multilined processes cannot be parallel.
- Multiline (Swiss)`threading`): Fits for I/O intensive (web-based request/file reading and writing), GIL is released while I/O is waiting.
- Multiprocess (Multiple Process)`multiprocessing`: bypassing GIL, inter-process communication (Queue/Pipe/Shared Memory), process pool.
- Apostilles (Asy)`asyncio`: Event Cycle + Consequence ()`async`/`await`) fit for high I/O, single-line open.
- `concurrent.futures`: `ThreadPoolExecutor` vs `ProcessPoolExecutor`, a unified Future interface.

## Memory management and garbage recycling
- Quoted: primary recovery mechanism, real-time good but unable to process loop references.
- GC:0/1/2 Generations, with new objects starting from 0 generations, the longer the chances of a promotion are lower.
- Recycle reference detection:`gc` the tag-cleaning algorithm of the module,`gc.collect()` Manual trigger.
- Memory optimization:`__slots__` Disable Dynamic Properties Dictionary,`sys.getsizeof`memory analysis tool (%)`tracemalloc`/`memory_profiler`).

## Type of system and engineering practice
- Type Hints: `typing` Modules (`Optional`/`Union`/`Generic`/`Protocol`Mypy static check.
- Dataclass definition, verification, sequenced selection.
- Package management:`pip` + `requirements.txt` vs `poetry`/`uv`(lock file, rely on parsing).
- Virtual environment:`venv`/`conda`, the separation project relies on avoiding version conflicts.
- Code Quality:`ruff` (lint + format), `pytest`(test frame),`pre-commit`(Git hooks).

## Interview trail template
- Did Python's GIL cause problems in your project? How?
- What's the function of the decorator? How does the decorator with parameters work?
- How do you check the memory leaks? What tools have you used?
- When you do a lot of data processing, do you use the generator or the list? What is the point of weighing?
