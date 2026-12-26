/* SPDX-License-Identifier: Apache-2.0
 * Takes the place of openbsd-compat/getrrsetbyname.c, which needs parts of the resolver that Android keeps to itself.
 * Only fingerprints from DNS use it. The app never asks for those: a person confirms a computer's key once, and then
 * it has to stay the same. So this always says that nothing was found. */
#include "includes.h"
#include "getrrsetbyname.h"

int
getrrsetbyname(const char *name, unsigned int cls, unsigned int type, unsigned int flags, struct rrsetinfo **res)
{
	(void)name; (void)cls; (void)type; (void)flags;
	*res = NULL;
	return ERRSET_FAIL;
}

void
freerrset(struct rrsetinfo *r)
{
	(void)r;
}
