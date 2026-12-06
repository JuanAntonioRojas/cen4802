# Staging: where every new build lands first.  Chatty logs and profiling are ON,
# so problems are easy to see before real users ever get the release.
environment      = "staging"
host_port        = 8081
jmx_port         = 9011
log_level        = "FINE"
memory_mb        = 384
enable_profiling = true
