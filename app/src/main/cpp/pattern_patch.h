#pragma once
#include <cstdint>
#include <vector>
// Returns number of replacements, or -1 on invalid args. Requires same-length from/to.
int replaceAllBytes(std::vector<uint8_t>& buf, const std::vector<uint8_t>& from, const std::vector<uint8_t>& to);
