1. we are actually doing 2 transactions in MongoDB, one to save document and other to save the outbox.
in scale things can fail when one is done but another one is not and system fails.
Present various approaches of how we can do this and once finaized we will implement.


2. in circuit breaker we are doing full text search on MongoDB which will be very slow.
If possible we can give limtied search functioanly based on names also and no need to do on content.
also something like startwith also do.
but mongo should not be slow in those fallbacks
my system can fail if ES is down bringing mongo also down under heavy load.

3. the ES that I am using is no where sharding data by tenant ID so all the same nodes are used for all search queries.
As the security can we have the ES shared first layer by tenantID and then further as needed based on the document data volumn
Since data is huge in ES it need to scale for huge docs as well as huge no of queries