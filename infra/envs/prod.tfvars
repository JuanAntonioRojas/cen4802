# Production: only builds that passed staging get here.  Quieter logs, more
# memory, and no profiler overhead.
environment      = "prod"
host_port        = 8080
jmx_port         = 9010
log_level        = "INFO"
memory_mb        = 512
enable_profiling = false
