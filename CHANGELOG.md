# [CHANGELOG] Control Blocks V1.1.0

## Description
No Description
****
## New Features
### Max Script Length Command
You can now modify the max script length (in characters) per block with OP Level 4 via the command: <br/>
`/controlblocks maxScriptLength <value>` <br/>
The value must be within 1000 (1,000) and 50000 (50,000). 
> **Warning!** <br/>
> Max Script Length is a Safety Guardrail to prevent NBT chunk ban. Be careful. <br/>

### Copy Before Crash Command
You can now set true or false if your script will copy to clipboard in case it is bigger than the char limit and the editor closes without saving. Command: <br/>
`/controlblocks copyBeforeCrash <true/false>` <br/>

### Help Command
You can now get information on each command with the command:<br/>
`/controlblocks help <command>`
****
## Other Changes
- Added emoji's to success and error messages;
- Added CHANGELOG.md;
- Added ADDONS_README.md;
- Added README.md;
- Added Guardrail to prevent crashes when saving script longer than the limit;
- Added `enabled` command to help command;
- Added `maxIterations` command to help command;
- Added `maxScriptLength` command to help command;
- Added `copyBeforeCrash` command to help command;
- Other bug fixes and improvements.